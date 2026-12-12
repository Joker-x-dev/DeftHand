package com.joker.defthand.feature.ai.impl.runtime.skill

import android.content.res.AssetManager
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 基于 APK assets 的内置技能来源。
 *
 * 内置技能随应用打包，只读且不可删除；装载失败只跳过该技能，不影响其它技能与主流程。
 * 资源枚举有数量与深度上限，超限部分被裁剪，读取方仍可按已知路径直接读取具体资源。
 *
 * @param assets assets 访问抽象
 * @author Joker.X
 */
internal class BuiltinSkillContentSource(
    private val assets: SkillAssetAccess,
) : SkillContentSource {

    /** 内置技能来源标识。 */
    override val origin: SkillOrigin = SkillOrigin.BUILTIN

    /**
     * 扫描并解析全部内置技能。
     *
     * @return 已解析技能，按标识排序
     * @author Joker.X
     */
    override fun loadSkills(): List<Skill> = assets.list(SkillPathGuard.SKILL_ROOT)
        .sorted()
        .mapNotNull { id ->
            if (!SkillPathGuard.isSafeSkillId(id)) return@mapNotNull null
            val text = readSkillText(id) ?: return@mapNotNull null
            SkillParser.parse(id, text)?.copy(origin = SkillOrigin.BUILTIN)
        }

    /**
     * 读取技能说明正文。
     *
     * @param skillId 技能标识
     * @return 正文，读取失败或不是文本时为 null
     * @author Joker.X
     */
    override fun readSkillText(skillId: String): String? {
        val id = SkillPathGuard.normalizeSkillId(skillId) ?: return null
        val read = readAssetText(
            SkillPathGuard.SKILL_ROOT + "/" + id + "/" + SkillPathGuard.SKILL_FILE,
            SkillTextDecoder.MAX_SKILL_BYTES,
        )
        return (read as? SkillTextRead.Text)?.text
    }

    /**
     * 递归列出技能目录内的资源相对路径。
     *
     * @param skillId 技能标识
     * @return 资源相对路径，按字典序排序
     * @author Joker.X
     */
    override fun listResources(skillId: String): List<String> {
        val id = SkillPathGuard.normalizeSkillId(skillId) ?: return emptyList()
        val result = mutableListOf<String>()
        collectResources(SkillPathGuard.SKILL_ROOT + "/" + id, "", result, 0)
        return result.sorted()
    }

    /**
     * 读取技能目录内的文本资源。
     *
     * @param skillId 技能标识
     * @param relativePath 原始资源相对路径
     * @return 资源读取结果
     * @author Joker.X
     */
    override fun readResource(skillId: String, relativePath: String): SkillResourceRead {
        val id = SkillPathGuard.normalizeSkillId(skillId) ?: return SkillResourceRead.NotFound
        val normalized = SkillPathGuard.normalizeRelativePath(relativePath)
            ?: return SkillResourceRead.PathOutsideRoot
        val read = readAssetText(
            SkillPathGuard.SKILL_ROOT + "/" + id + "/" + normalized,
            SkillTextDecoder.MAX_RESOURCE_BYTES,
        )
        return when (read) {
            is SkillTextRead.Text -> SkillResourceRead.Content(normalized, read.text)
            SkillTextRead.NotFound -> SkillResourceRead.NotFound
            SkillTextRead.Binary -> SkillResourceRead.Binary
            SkillTextRead.TooLarge -> SkillResourceRead.TooLarge
            SkillTextRead.Failed -> SkillResourceRead.Failed
        }
    }

    /**
     * 递归收集资源路径。
     *
     * @param root 技能根目录
     * @param prefix 当前相对前缀
     * @param result 结果集合
     * @param depth 当前深度
     * @author Joker.X
     */
    private fun collectResources(
        root: String,
        prefix: String,
        result: MutableList<String>,
        depth: Int,
    ) {
        if (depth > MAX_DEPTH || result.size >= MAX_RESOURCES) return
        val path = if (prefix.isEmpty()) root else root + "/" + prefix
        assets.list(path).sorted().forEach { name ->
            if (result.size >= MAX_RESOURCES) return
            val relative = if (prefix.isEmpty()) name else prefix + "/" + name
            if (assets.list(path + "/" + name).isEmpty()) {
                result += relative
            } else {
                collectResources(root, relative, result, depth + 1)
            }
        }
    }

    /**
     * 按字节上限读取 assets 文本。
     *
     * @param path assets 路径
     * @param maxBytes 字节上限
     * @return 读取结果
     * @author Joker.X
     */
    private fun readAssetText(path: String, maxBytes: Int): SkillTextRead {
        val stream = try {
            assets.open(path) ?: return SkillTextRead.NotFound
        } catch (_: FileNotFoundException) {
            return SkillTextRead.NotFound
        } catch (_: IOException) {
            return SkillTextRead.Failed
        }
        return SkillTextDecoder.read(stream, maxBytes)
    }

    /** 资源枚举上限。 */
    private companion object {

        /** 资源枚举数量上限。 */
        const val MAX_RESOURCES = 100

        /** 资源枚举深度上限。 */
        const val MAX_DEPTH = 4
    }
}

/**
 * 基于 [AssetManager] 的 assets 访问实现。
 *
 * 只包装清单与打开两项能力，异常统一收敛为空结果，调用方按空清单处理即可。
 *
 * @param assetManager 应用资产管理器
 * @author Joker.X
 */
internal class AssetManagerSkillAssetAccess(
    private val assetManager: AssetManager,
) : SkillAssetAccess {

    /**
     * 列出目录下的直接子项名称。
     *
     * @param path assets 路径
     * @return 子项名称，目录不存在时为空列表
     * @author Joker.X
     */
    override fun list(path: String): List<String> =
        runCatching { assetManager.list(path)?.toList().orEmpty() }.getOrDefault(emptyList())

    /**
     * 打开 assets 文件。
     *
     * @param path assets 路径
     * @return 输入流，文件不存在时为 null
     * @author Joker.X
     */
    override fun open(path: String): InputStream? = try {
        assetManager.open(path)
    } catch (_: FileNotFoundException) {
        null
    } catch (_: IOException) {
        null
    }
}
