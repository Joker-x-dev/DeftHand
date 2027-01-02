package com.joker.defthand

import androidx.test.platform.app.InstrumentationRegistry
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.record.api.model.RecordStepType
import com.joker.defthand.feature.record.api.state.RecordMacroState
import dagger.hilt.android.EntryPointAccessors
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeNotNull
import org.junit.Test

/** 在关闭执行服务的测试设备上使用包含妙手和 Gmail 的桌面快照。 */
class AutomationWorkflowTest {
    /** 验证快照查询、两种自动化格式的编辑与错误保护。 */
    @Test
    fun manageAutomation() {
        val id = InstrumentationRegistry.getArguments().getString("snapshot")
        assumeNotNull(id)
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val executor = EntryPointAccessors.fromApplication(context, AutomationTestEntryPoint::class.java).executor()
        val original = RecordMacroState.selectedMacroIdFlow.value
        val name = "验收" + System.currentTimeMillis()
        /**
         * @param op 操作名
         * @param fields 操作参数
         * @param ok 预期成功状态
         * @return 工具结果
         */
        fun call(op: String, vararg fields: Pair<String, Any>, ok: Boolean = true): JSONObject {
            val args = JSONObject().put("op", op).put("package_name", "com.google.android.apps.nexuslauncher")
                .put("snapshot_id", id).put("target", "妙手").put("name", name).put("subscription", name)
            fields.forEach { args.put(it.first, it.second) }
            val result = JSONObject(executor.execute(ToolCall(UUID.randomUUID().toString(), "manage_automation", args.toString())).content)
            assertEquals("$op " + result.optString("message"), ok, result.getBoolean("ok"))
            return result
        }
        check(call("snapshot.list").toString().contains(id!!))
        check(call("snapshot.search").getJSONArray("targets").length() > 0)
        for (kind in listOf("macro", "rule")) {
            val group = "group" to "验收组"
            val key = if (kind == "macro") "name" else "subscription"
            var active = name
            call("$kind.create", group)
            try {
                if (kind == "rule") {
                    call("rule.delete", ok = false)
                    call("rule.delete", group, "delete_subscription" to true, ok = false)
                }
                check(call("$kind.list").getString("names").contains(name))
                call("$kind.create", group, ok = false)
                call("$kind.insert", group, "step" to 2, "target" to "Gmail")
                call("$kind.reorder", group, "order" to JSONArray("[2,1]"))
                val before = call("$kind.steps", group).getString("steps")
                check("2." in before)
                call("$kind.reorder", group, "order" to JSONArray("[1,1]"), ok = false)
                call("$kind.timing", group, "step" to 3, "delay_ms" to 10, ok = false)
                call("$kind.retarget", group, "step" to 1, "target" to name, ok = false)
                call("$kind.retarget", group, "step" to 1, "package_name" to "invalid", ok = false)
                assertEquals(before, call("$kind.steps", group).getString("steps"))
                call("$kind.retarget", group, "step" to 1, "target" to "相册")
                call("$kind.timing", group, "step" to 1, "delay_ms" to 321, "duration_ms" to 123)
                val keep = if (kind == "macro") "macro.keepSteps" else "rule.keepRules"
                call(keep, group, "keep" to JSONArray("[1]"))
                val steps = call("$kind.steps", group).getString("steps")
                check("321ms" in steps && "123ms" in steps && "2." !in steps)
                if (kind == "macro") {
                    val macro = RecordMacroState.macros.single { it.name == name }
                    val input = macro.steps.single().copy(type = RecordStepType.INPUT, text = "10086")
                    check(runBlocking { RecordMacroState.saveDraft(macro.copy(steps = listOf(input)), macro) })
                    call("macro.input", "step" to 1, "text" to "1008")
                    assertEquals("1008", RecordMacroState.macros.single { it.name == name }.steps.single().text)
                }
                for (enabled in listOf(true, false)) {
                    call("$kind.setEnabled", "enabled" to enabled)
                    assertEquals(enabled, call("$kind.steps", group).getBoolean("enabled"))
                }
                // 独立同类对象验证重名保护，避免覆盖原记录。
                val conflict = name + "重复"
                call("$kind.create", group, key to conflict)
                try {
                    call("$kind.rename", "new_name" to conflict, ok = false)
                    call("$kind.steps", group)
                    call("$kind.steps", group, key to conflict)
                } finally {
                    call("$kind.delete", key to conflict, "delete_subscription" to (kind == "rule"))
                }
                call("$kind.rename", "new_name" to name + "新")
                active = name + "新"
                call("$kind.steps", key to active, group)
            } finally {
                try {
                    call("$kind.delete", key to active, "delete_subscription" to (kind == "rule"))
                } finally {
                    if (kind == "macro") RecordMacroState.selectMacro(original)
                }
            }
            check(name !in call("$kind.list").getString("names"))
        }
    }
}
