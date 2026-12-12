package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.NoSuchFileException
import kotlinx.serialization.json.JsonObject
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 文件工具结果转换。
 *
 * 把操作层的正常字段或 [AgentFileToolException] 转换为统一的工具结果：成功载荷合并操作字段，
 * 失败载荷携带原因码、面向模型的说明与附加字段。异常类型与文件系统错误在边界处收敛，
 * 调用方只处理结构化结果。
 *
 * @author Joker.X
 */
internal object AgentFileToolFailures {

    /**
     * 执行文件操作并转换为工具结果。
     *
     * @param block 返回结果字段的文件操作
     * @return 工具执行结果
     * @author Joker.X
     */
    fun outcomeOf(block: () -> JsonObject): AgentToolOutcome = try {
        val fields = block()
        AgentToolOutcome.success {
            fields.forEach { (key, value) -> put(key, value) }
        }
    } catch (failure: AgentFileToolException) {
        AgentToolOutcome.failure(code = failure.code, message = failure.message.orEmpty()) {
            failure.extra.forEach { (key, value) -> put(key, value) }
        }
    } catch (_: NoSuchFileException) {
        AgentToolOutcome.failure(AgentToolErrorCodes.FILE_NOT_FOUND, "文件或目录不存在。")
    } catch (_: AccessDeniedException) {
        AgentToolOutcome.failure(AgentToolErrorCodes.FILE_ACCESS_DENIED, "文件访问未授权。")
    } catch (_: SecurityException) {
        AgentToolOutcome.failure(AgentToolErrorCodes.FILE_ACCESS_DENIED, "文件访问未授权。")
    } catch (_: IllegalArgumentException) {
        AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, "文件工具参数无效。")
    } catch (_: IOException) {
        AgentToolOutcome.failure(AgentToolErrorCodes.FILE_IO_ERROR, "文件读写失败，检查当前授权与文件状态。")
    }
}
