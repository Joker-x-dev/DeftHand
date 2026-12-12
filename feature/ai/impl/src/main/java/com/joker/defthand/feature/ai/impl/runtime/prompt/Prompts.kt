package com.joker.defthand.feature.ai.impl.runtime.prompt

import android.content.Context
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 随 App 发布的提示词资源。
 *
 * 提示词正文以 Markdown 存放在 `assets/prompts/` 下，模板中的 `{{name}}` 由调用方填充；
 * 漏填的占位符直接抛出 [IllegalArgumentException]，避免把占位符原样发给模型。
 *
 * 移植自 Mika（`com.wangzan101.mika.core.prompt.Prompts`），改动：
 * 资源读取由 JVM classpath 改为 Android `assets`，上下文取自 [AppRuntimeContext]；
 * 新增 `{{#name}}…{{/name}}` 可选段落渲染，承载按条件出现的段落。
 *
 * @author Joker.X
 */
object Prompts {

    /** 提示词资源在 assets 下的目录名。 */
    const val ASSET_DIR = "prompts"

    /** 提示词原文缓存，进程内只读取一次。 */
    private val cache = ConcurrentHashMap<String, String>()

    /** 显式绑定的应用上下文，未绑定时回落到 [AppRuntimeContext]。 */
    @Volatile
    private var boundContext: Context? = null

    /**
     * 占位符匹配：`{{name}}` 中的名称允许字母、数字与下划线。
     *
     * 收尾的花括号必须转义：Android 的冰岛正则引擎不接受未转义的 `}`，
     * 而 JVM 正则接受，因此该写法只在真机上才会抛 [java.util.regex.PatternSyntaxException]。
     */
    private val PLACEHOLDER = Regex("\\{\\{([A-Za-z0-9_]+)\\}\\}")

    /** 可选段落匹配：`{{#name}}…{{/name}}`，名称与占位符规则一致。 */
    private val SECTION = Regex("\\{\\{#([A-Za-z0-9_]+)\\}\\}([\\s\\S]*?)\\{\\{/\\1\\}\\}")

    /**
     * 绑定读取提示词所用的应用上下文。
     *
     * 应用进程启动后由 [AppRuntimeContext] 提供上下文，显式绑定只用于提前注入或测试场景。
     *
     * @param context 任意可获取 assets 的上下文，内部只保留 Application 上下文
     * @author Joker.X
     */
    fun initialize(context: Context) {
        boundContext = context.applicationContext
        cache.clear()
    }

    /**
     * 读取提示词资源原文。
     *
     * @param name 相对 [ASSET_DIR] 的文件名，例如 `system.md`
     * @return 去掉首尾空白的资源正文
     * @throws IllegalStateException 资源不存在、读取失败或内容为空时抛出
     * @author Joker.X
     */
    fun read(name: String): String = cache.getOrPut(name) {
        val context = requireContext()
        val text = try {
            context.assets.open("$ASSET_DIR/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: IOException) {
            throw IllegalStateException("提示词资源读取失败：$ASSET_DIR/$name", e)
        }
        if (text.isBlank()) throw IllegalStateException("提示词资源内容为空：$ASSET_DIR/$name")
        text.trim()
    }

    /**
     * 系统提示词模板。
     *
     * @return `prompts/system.md` 的原文，其中 `{{tools}}` 待填充
     * @author Joker.X
     */
    fun system(): String = read("system.md")

    /**
     * 规划提示词模板。
     *
     * @return `prompts/planning.md` 的原文，其中 `{{task}}` 待填充
     * @author Joker.X
     */
    fun planning(): String = read("planning.md")

    /**
     * 读取普通对话的系统提示。
     *
     * 闲聊、问答与内容生成走这条提示，与自动化执行的系统提示相互独立。
     *
     * @return 对话系统提示全文
     * @author Joker.X
     */
    fun chat(): String = read("chat.md")

    /**
     * 读取「转换为录制或规则」的整理提示。
     *
     * 步骤取舍与命名规则都在这里，转换器只按结论执行。
     *
     * @return `prompts/convert-refine.md` 的原文
     * @author Joker.X
     */
    fun convertRefine(): String = read("convert-refine.md")

    /**
     * 读取转换结果的二次校验提示。
     *
     * @return `prompts/convert-verify.md` 的原文
     * @author Joker.X
     */
    fun convertVerify(): String = read("convert-verify.md")

    /**
     * 读取技能意图确认提示。
     *
     * 关键词只能给出候选技能，是否真的要在现在执行，交给模型判断一次。
     *
     * @return `prompts/skill-route.md` 的原文
     * @author Joker.X
     */
    fun skillRoute(): String = read("skill-route.md")

    /**
     * 观察提示词模板。
     *
     * @return `prompts/observation.md` 的原文，含可选段落与多个待填充占位符
     * @author Joker.X
     */
    fun observation(): String = read("observation.md")

    /**
     * 替换模板中的 `{{name}}` 占位符。
     *
     * 单遍替换：已填入的值即使包含 `{{…}}` 也不会被再次展开。
     *
     * @param template 模板原文
     * @param vars 占位符名到值的映射，值允许为 null（按空串处理）
     * @return 替换后的文本
     * @throws IllegalArgumentException 模板中出现的占位符未在 [vars] 中给出时抛出
     * @author Joker.X
     */
    fun fill(template: String, vars: Map<String, Any?>): String = PLACEHOLDER.replace(template) { match ->
        val key = match.groupValues[1]
        require(vars.containsKey(key)) { "提示词占位符未填充：{{$key}}" }
        vars[key]?.toString().orEmpty()
    }

    /**
     * 渲染带可选段落的模板。
     *
     * `{{#name}}…{{/name}}` 段落按对应变量是否为空决定保留或移除，段落内的普通占位符在保留时继续替换。
     *
     * @param template 模板原文
     * @param vars 占位符名到值的映射，值允许为 null（按空串处理）
     * @return 渲染后的文本
     * @throws IllegalArgumentException 占位符或段落变量未在 [vars] 中给出时抛出
     * @author Joker.X
     */
    fun render(template: String, vars: Map<String, Any?>): String {
        val stripped = SECTION.replace(template) { match ->
            val key = match.groupValues[1]
            require(vars.containsKey(key)) { "提示词占位符未填充：{{$key}}" }
            if (vars[key]?.toString().isNullOrBlank()) "" else match.groupValues[2]
        }
        return fill(stripped, vars)
    }

    /**
     * 获取 assets 读取上下文。
     *
     * @return 应用上下文
     * @throws IllegalStateException 上下文尚未就绪时抛出
     * @author Joker.X
     */
    private fun requireContext(): Context =
        boundContext ?: AppRuntimeContext.applicationOrNull
            ?: throw IllegalStateException("提示词上下文未初始化：需在 Application 启动后读取提示词")
}
