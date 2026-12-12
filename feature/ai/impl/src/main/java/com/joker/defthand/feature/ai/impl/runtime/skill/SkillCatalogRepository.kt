package com.joker.defthand.feature.ai.impl.runtime.skill

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.joker.defthand.feature.ai.impl.model.AiSkillItem
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 技能管理仓库。
 *
 * 页面与技能引擎之间的唯一入口：装载列表、开关启停、读取说明、GitHub 发现、安装与卸载都经本类，
 * ViewModel 不接触技能目录、压缩包与网络通道。技能根目录、缓存目录与外部下载都收敛在这里，
 * 页面因此不直接访问文件系统。
 *
 * 两种安装来源最终都落到同一个 [SkillPackageInstaller]：GitHub 安装先下载压缩包，本地导入先把
 * 系统文件选择器给出的 content URI 复制到缓存目录；来源差异只存在于「如何得到压缩包」，
 * 检查、事务、回滚与恢复完全共用。
 *
 * @param context 应用上下文，用于安装临时文件
 * @param registry 技能仓库
 * @param installer 技能包安装器
 * @param discovery GitHub 技能发现
 * @param downloader 技能包下载通道
 * @param settingsState 技能启用状态
 * @author Joker.X
 */
@Singleton
internal class SkillCatalogRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val registry: SkillRegistry,
    private val installer: SkillPackageInstaller,
    private val discovery: SkillGitHubDiscovery,
    private val downloader: OkHttpSkillGitHubTransport,
    private val settingsState: SkillSettingsState,
) {

    /**
     * 准备技能目录。
     *
     * 先恢复上次未完成的安装事务再重新扫描来源，保证页面看到的是完整技能而不是半装目录。
     *
     * @return 准备结果
     * @author Joker.X
     */
    suspend fun prepare(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            installer.recoverPendingOperations()
            registry.refresh()
        }
    }

    /**
     * 读取全部技能。
     *
     * @return 技能列表，按来源与标识排序
     * @author Joker.X
     */
    suspend fun loadSkills(): Result<List<AiSkillItem>> = withContext(Dispatchers.IO) {
        runCatching {
            registry.all()
                .map { skill ->
                    AiSkillItem(
                        id = skill.id,
                        name = skill.name,
                        display = skill.display,
                        description = skill.description,
                        examples = skill.examples,
                        origin = skill.origin,
                        enabled = skill.enabled,
                        removable = skill.origin == SkillOrigin.INSTALLED,
                        resourceCount = runCatching { registry.listResources(skill.id) }
                            .getOrDefault(emptyList())
                            .size,
                    )
                }
                .sortedWith(
                    compareBy<AiSkillItem> { item -> if (item.installed) 0 else 1 }
                        .thenBy { item -> item.id },
                )
        }
    }

    /**
     * 更新技能启用状态。
     *
     * @param skillId 技能标识
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun setEnabled(skillId: String, enabled: Boolean) {
        settingsState.setEnabled(skillId, enabled)
    }

    /**
     * 读取技能说明正文。
     *
     * @param skillId 技能标识
     * @return 正文，读取失败时为 null
     * @author Joker.X
     */
    suspend fun readBody(skillId: String): String? = withContext(Dispatchers.IO) {
        registry.readSkillText(skillId)
    }

    /**
     * 从 GitHub 仓库发现可安装技能。
     *
     * @param repository 仓库引用，支持 owner/repo 与 GitHub 链接
     * @return 发现结果
     * @author Joker.X
     */
    suspend fun inspect(repository: String): SkillDiscoveryResult = withContext(Dispatchers.IO) {
        discovery.discover(repository)
    }

    /**
     * 从 GitHub 仓库安装技能。
     *
     * 下载压缩包到应用缓存目录后交给安装器处理，安装结束无论成败都删除临时文件；
     * 安装成功后刷新技能目录并清除同名的关闭记录，使新装技能立即可用。
     *
     * @param repository 仓库标识，形如 owner/repo
     * @param ref 分支、标签或提交
     * @param relativePath 技能目录在仓库内的相对路径
     * @param replaceExisting 目标已存在时是否覆盖
     * @return 安装结果
     * @author Joker.X
     */
    suspend fun install(
        repository: String,
        ref: String,
        relativePath: String,
        replaceExisting: Boolean = false,
    ): SkillInstallResult = withContext(Dispatchers.IO) {
        val archive = File(context.cacheDir, "skill-" + UUID.randomUUID().toString() + ".zip")
        try {
            val parts = repository.split('/')
            if (parts.size != 2) {
                return@withContext SkillInstallResult.Failure(
                    SkillInstallError(SkillInstallErrorCode.INVALID_ARCHIVE, "仓库地址格式不正确。"),
                )
            }
            val downloaded = downloader.download(
                owner = parts[0],
                repository = parts[1],
                ref = ref,
                destination = archive,
            )
            if (downloaded.isFailure) {
                return@withContext SkillInstallResult.Failure(
                    SkillInstallError(
                        SkillInstallErrorCode.INVALID_ARCHIVE,
                        "技能包下载失败：" + (downloaded.exceptionOrNull()?.message ?: "网络错误"),
                    ),
                )
            }
            applyInstalled(
                installer.install(
                    archive = archive,
                    candidatePath = relativePath,
                    replaceExisting = replaceExisting,
                ),
            )
        } finally {
            runCatching { archive.delete() }
        }
    }

    /**
     * 从系统文件选择器导入本地技能包。
     *
     * 只接受 content URI：其它 scheme 无法保证读取权限来源，直接按非法技能包拒绝。
     * 复制阶段按压缩包体积上限逐块写入，超限即中止，避免把超大文件完整落盘；
     * 复制完成后与 GitHub 安装走同一个安装入口，压缩包临时文件在结束时删除。
     *
     * @param uri 系统文件选择器返回的 content URI 字符串
     * @param replaceExisting 目标已存在时是否覆盖
     * @return 安装结果
     * @author Joker.X
     */
    suspend fun importArchive(
        uri: String,
        replaceExisting: Boolean = false,
    ): SkillInstallResult = withContext(Dispatchers.IO) {
        val parsed = runCatching { Uri.parse(uri) }.getOrNull()
        if (parsed == null || parsed.scheme != ContentResolver.SCHEME_CONTENT) {
            return@withContext SkillInstallResult.Failure(
                SkillInstallError(
                    SkillInstallErrorCode.INVALID_ARCHIVE,
                    "只能导入系统文件选择器提供的技能包。",
                ),
            )
        }
        val archive = File(context.cacheDir, "skill-import-" + UUID.randomUUID().toString() + ".zip")
        try {
            val copiedBytes = runCatching {
                context.contentResolver.openInputStream(parsed)?.use { input ->
                    archive.outputStream().use { output -> copyArchive(input, output) }
                }
            }.getOrNull()
            when {
                copiedBytes == null -> SkillInstallResult.Failure(
                    SkillInstallError(
                        SkillInstallErrorCode.INVALID_ARCHIVE,
                        "无法读取所选文件，请重新选择技能包。",
                    ),
                )

                copiedBytes < 0 -> SkillInstallResult.Failure(
                    SkillInstallError(
                        SkillInstallErrorCode.ARCHIVE_TOO_LARGE,
                        "技能包超过体积上限。",
                    ),
                )

                else -> applyInstalled(
                    installer.install(
                        archive = archive,
                        candidatePath = null,
                        replaceExisting = replaceExisting,
                    ),
                )
            }
        } finally {
            runCatching { archive.delete() }
        }
    }

    /**
     * 卸载已安装技能。
     *
     * @param skillId 技能标识
     * @return 卸载结果，成功时刷新技能目录并清除开关记录
     * @author Joker.X
     */
    suspend fun uninstall(skillId: String): SkillRemoveResult = withContext(Dispatchers.IO) {
        val result = installer.uninstall(skillId)
        if (result is SkillRemoveResult.Success) {
            registry.refresh()
            settingsState.forget(skillId)
        }
        result
    }

    /**
     * 应用安装成功后的副作用。
     *
     * 安装成功后刷新技能目录并清除同名关闭记录，使新装技能立即可用；
     * 失败结果原样返回，由调用方按错误码展示原因。
     *
     * @param result 安装结果
     * @return 同一安装结果
     * @author Joker.X
     */
    private fun applyInstalled(result: SkillInstallResult): SkillInstallResult {
        if (result is SkillInstallResult.Success) {
            registry.refresh()
            result.installed.forEach { installed -> settingsState.setEnabled(installed.id, true) }
        }
        return result
    }

    /**
     * 把所选文件复制到缓存目录。
     *
     * @param input 文件输入流
     * @param output 缓存文件输出流
     * @return 写入字节数，超过压缩包上限时为 -1
     * @author Joker.X
     */
    private fun copyArchive(input: InputStream, output: OutputStream): Long {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > SkillArchiveValidation.MAX_ARCHIVE_BYTES) return -1
            output.write(buffer, 0, read)
        }
        return total
    }

    private companion object {

        /** 复制缓冲大小。 */
        const val COPY_BUFFER_BYTES = 16 * 1024
    }
}
