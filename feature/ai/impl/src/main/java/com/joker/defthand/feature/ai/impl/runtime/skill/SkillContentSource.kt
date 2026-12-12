package com.joker.defthand.feature.ai.impl.runtime.skill

import java.io.InputStream
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 技能资源读取结果。
 *
 * @author Joker.X
 */
internal sealed interface SkillResourceRead {

    /**
     * 读取到文本资源。
     *
     * @param relativePath 收敛后的资源相对路径
     * @param text 资源全文
     * @author Joker.X
     */
    data class Content(val relativePath: String, val text: String) : SkillResourceRead

    /** 资源不存在。 */
    data object NotFound : SkillResourceRead

    /** 路径越出技能目录。 */
    data object PathOutsideRoot : SkillResourceRead

    /** 资源不是 UTF-8 文本。 */
    data object Binary : SkillResourceRead

    /** 资源超过单次读取上限。 */
    data object TooLarge : SkillResourceRead

    /** 资源读取失败。 */
    data object Failed : SkillResourceRead
}

/**
 * 技能内容来源。
 *
 * 一个来源对应一种载体（APK assets 或应用私有目录），负责枚举其中的技能、读取说明正文、
 * 枚举并读取技能目录内的文本资源。注册表只依赖本契约完成多来源合并，新增载体时实现本接口即可，
 * 读取方不需要区分来源。
 *
 * 实现必须自行收敛路径：调用方传入的是原始相对路径，来源有责任拒绝越界路径。
 *
 * @author Joker.X
 */
internal interface SkillContentSource {

    /** 该来源产出的技能归属。 */
    val origin: SkillOrigin

    /**
     * 枚举并解析来源内的全部技能。
     *
     * @return 已解析技能，缺少元数据或读取失败的文件被跳过
     * @author Joker.X
     */
    fun loadSkills(): List<Skill>

    /**
     * 读取技能说明正文。
     *
     * @param skillId 技能标识
     * @return 正文，文件缺失或不是文本时为 null
     * @author Joker.X
     */
    fun readSkillText(skillId: String): String?

    /**
     * 列出技能目录内的资源相对路径。
     *
     * @param skillId 技能标识
     * @return 资源相对路径，按字典序排序
     * @author Joker.X
     */
    fun listResources(skillId: String): List<String>

    /**
     * 读取技能目录内的文本资源。
     *
     * @param skillId 技能标识
     * @param relativePath 原始资源相对路径
     * @return 资源读取结果
     * @author Joker.X
     */
    fun readResource(skillId: String, relativePath: String): SkillResourceRead

    /** 丢弃内部缓存，使下次枚举重新读取载体。 */
    fun invalidate() = Unit
}

/**
 * APK assets 访问抽象。
 *
 * AssetManager 是 Android 框架类型，直接依赖会让装配路径无法在 JVM 单元测试中构造；
 * 本契约只保留清单与打开两项能力，测试可提供基于内存的假实现。
 *
 * @author Joker.X
 */
internal interface SkillAssetAccess {

    /**
     * 列出目录下的直接子项名称。
     *
     * @param path assets 路径
     * @return 子项名称，目录不存在时为空列表
     * @author Joker.X
     */
    fun list(path: String): List<String>

    /**
     * 打开 assets 文件。
     *
     * @param path assets 路径
     * @return 输入流，文件不存在时为 null
     * @author Joker.X
     */
    fun open(path: String): InputStream?
}
