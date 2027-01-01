package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 文本与系统工具目录。
 *
 * 声明文本写入、剪贴板、系统按键、等待与系统面板工具的 Schema。参数名、必填项与枚举值取自 Eta
 * 同名工具，模型侧调用契约保持一致。
 *
 * PASTE 通过剪贴板读取和无障碍输入实现，运行时检查剪贴板可读性与输入焦点。
 *
 * 历史工具名 input_text、replace_text、clear_text、paste_text 只在需求注册表登记执行条件，
 * 不进入本目录：模型侧的文本写入统一由 type_text 承担，避免同类入口并存。
 *
 * @author Joker.X
 */
internal class AgentTextSystemToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.TEXT_SYSTEM

    /**
     * 列出文本与系统工具条目。
     *
     * @param options 目录开关，文本工具不参与分组开关
     * @param capabilities 当前设备能力快照，[press_key] 的按键集合按其收窄
     * @return 文本与系统工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> = listOf(
        agentToolDescriptor(
            name = BuiltinTool.TYPE_TEXT,
            description = DESCRIPTION_TYPE_TEXT,
            properties = mapOf(
                "text" to AgentToolSchema.text("要写入输入框的文本，中文、emoji 与长文本可直接传入。", maxLength = 4_000),
                "mode" to AgentToolSchema.enumString("replace 整体替换（默认），append 在光标处插入。", "replace", "append"),
                "index" to AgentToolSchema.integer(
                    "可选，editable 节点 index；仅 replace 可用，必须同时传入同一次观察的 observation_id。",
                ),
                "observation_id" to AgentToolSchema.text("指定 index 时必传，与 index 来自同一次最近的观察。"),
                "submit" to AgentToolSchema.boolean("写入后按输入法回车提交，默认 false。"),
            ),
            required = listOf("text"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.SET_CLIPBOARD,
            description = DESCRIPTION_SET_CLIPBOARD,
            properties = mapOf(
                "text" to AgentToolSchema.text("要写入系统剪贴板的文本。", maxLength = 20_000),
            ),
            required = listOf("text"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.GET_CLIPBOARD,
            description = DESCRIPTION_GET_CLIPBOARD,
        ),
        agentToolDescriptor(
            name = BuiltinTool.PRESS_KEY,
            description = DESCRIPTION_PRESS_KEY,
            properties = mapOf(
                "button" to AgentToolSchema.enumString(
                    DESCRIPTION_BUTTON,
                    *SYSTEM_BUTTONS,
                ),
            ),
            required = listOf("button"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.WAIT,
            description = DESCRIPTION_WAIT,
            properties = mapOf(
                "duration_ms" to AgentToolSchema.integer("等待时长，100 到 30000，默认 1000。"),
            ),
        ),
        agentToolDescriptor(
            name = BuiltinTool.WAIT_FOR_TEXT,
            description = DESCRIPTION_WAIT_FOR_TEXT,
            properties = mapOf(
                "text" to AgentToolSchema.text("要等待出现的文本或描述。"),
                "timeout_ms" to AgentToolSchema.integer("最长等待时间，500 到 60000，默认 10000。"),
                "include_desc" to AgentToolSchema.boolean("是否匹配 content-desc，默认 true。"),
                "match" to AgentToolSchema.enumString(
                    "匹配方式，默认 contains。",
                    "contains",
                    "exact",
                    "prefix",
                    "regex",
                ),
            ),
            required = listOf("text"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.WAIT_FOR_PACKAGE,
            description = DESCRIPTION_WAIT_FOR_PACKAGE,
            properties = mapOf(
                "package_name" to AgentToolSchema.text("目标 Android 包名。"),
                "timeout_ms" to AgentToolSchema.integer("最长等待时间，500 到 60000，默认 10000。"),
            ),
            required = listOf("package_name"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.OPEN_SYSTEM_PANEL,
            description = DESCRIPTION_OPEN_SYSTEM_PANEL,
            properties = mapOf(
                "panel" to AgentToolSchema.enumString("要打开的系统面板。", "notifications", "quick_settings"),
            ),
            required = listOf("panel"),
        ),
    )

    /** 文本与系统工具面向模型的用途说明与按键声明。 */
    private companion object {

        /** 无障碍按键和剪贴板输入动作。 */
        val SYSTEM_BUTTONS = arrayOf("BACK", "HOME", "ENTER", "RECENTS", "PASTE", "NOTIFICATIONS", "QUICK_SETTINGS")

        /** 文本写入。 */
        const val DESCRIPTION_TYPE_TEXT =
            "向输入框写入文本，结果会读回校验。默认 mode=replace 把整个输入框替换为 text，text 为空即清空；" +
                "mode=append 在当前光标处插入。指定 index 时写入该 editable 节点，不必先点击；不指定时写入当前输入焦点。" +
                "submit=true 写入后按输入法回车，用于搜索、发送；结果 submitted=false 时说明文本已写入但未提交，" +
                "改为点击发送按钮，不要重复输入。中文、emoji、长文本都直接传入，无需借助剪贴板。"

        /** 写入剪贴板。 */
        const val DESCRIPTION_SET_CLIPBOARD =
            "把文本写入系统剪贴板。适合准备粘贴长文本、中文、emoji 或特殊字符。"

        /** 读取剪贴板。 */
        const val DESCRIPTION_GET_CLIPBOARD =
            "读取系统剪贴板文本。Android 版本或后台限制可能导致读取失败。"

        /** 系统按键。 */
        const val DESCRIPTION_PRESS_KEY =
            "按系统按键或全局动作。BACK/HOME/RECENTS/NOTIFICATIONS/QUICK_SETTINGS 优先走无障碍全局动作；" +
                "ENTER 优先走输入法回车。"

        /** 按键枚举说明。 */
        const val DESCRIPTION_BUTTON =
            "系统按键；输入文本请使用 type_text。"

        /** 等待。 */
        const val DESCRIPTION_WAIT =
            "等待一段时间，让动画、网络加载或页面跳转完成。不要用它代替 wait_for_text/wait_for_package 的可验证等待。"

        /** 等待文本。 */
        const val DESCRIPTION_WAIT_FOR_TEXT =
            "等待当前屏幕出现指定文本或描述，适合点击后确认页面已到达、列表加载完成、弹窗出现。"

        /** 等待包名。 */
        const val DESCRIPTION_WAIT_FOR_PACKAGE =
            "等待指定 Android package 到前台，适合 launch_app/open_uri 后确认目标应用已打开。"

        /** 打开系统面板。 */
        const val DESCRIPTION_OPEN_SYSTEM_PANEL =
            "打开通知栏或快捷设置面板。"
    }
}
