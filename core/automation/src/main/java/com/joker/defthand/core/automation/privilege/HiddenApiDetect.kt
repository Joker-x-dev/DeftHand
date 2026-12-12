package com.joker.defthand.core.automation.privilege

import com.joker.defthand.core.foundation.util.log.AppLogger
import java.lang.reflect.Method
import kotlin.reflect.KClass

/**
 * 隐藏 API 存在性探测。
 *
 * 不同 Android 版本上隐藏方法的签名可能变化，因此在使用前按候选签名逐个探测，
 * 探测不到时抛出异常交由调用方决定降级策略。
 *
 * @author Joker.X
 */

/**
 * 判断隐藏类是否可加载。
 *
 * @param className 类名
 * @return 可加载时返回 true
 * @author Joker.X
 */
fun detectHiddenClass(className: String): Boolean {
    return try {
        Class.forName(className, false, object {}.javaClass.classLoader)
        true
    } catch (_: ClassNotFoundException) {
        false
    } catch (_: LinkageError) {
        false
    }
}

/**
 * 按候选签名探测隐藏方法，返回匹配上的标记值。
 *
 * @param methodName 方法名
 * @param signatures 候选签名，值为命中时返回的标记，第二个元素为参数类型列表
 * @return 命中的标记值
 * @throws NoSuchMethodException 未找到方法或签名都不匹配时抛出
 * @author Joker.X
 */
fun KClass<*>.detectHiddenMethod(
    methodName: String,
    vararg signatures: Pair<Int, List<KClass<*>>>,
): Int {
    val targetClass = java
    val namedMethods = targetClass.methods.filter { it.name == methodName }
    namedMethods.forEach { method ->
        val parameterTypes = method.parameterTypes
        signatures.forEach { (value, expectedTypes) ->
            if (contentEquals(parameterTypes, expectedTypes)) {
                return value
            }
        }
    }
    if (namedMethods.isEmpty()) {
        throw NoSuchMethodException("${targetClass.name}::$methodName not found")
    }
    AppLogger.d("detectHiddenMethod", *namedMethods.map { it.simpleString() }.toTypedArray())
    throw NoSuchMethodException("${targetClass.name}::$methodName not match")
}

/**
 * 判断隐藏字段是否存在。
 *
 * @param fieldName 字段名
 * @return 存在时返回 true
 * @author Joker.X
 */
fun KClass<*>.detectHiddenField(fieldName: String): Boolean {
    return try {
        java.getField(fieldName)
        true
    } catch (_: NoSuchFieldException) {
        false
    }
}

/**
 * 比较方法参数类型与候选签名。
 *
 * @param array 实际参数类型
 * @param list 候选参数类型
 * @return 一致时返回 true
 * @author Joker.X
 */
private fun contentEquals(array: Array<Class<*>>, list: List<KClass<*>>): Boolean {
    if (array.size != list.size) return false
    repeat(array.size) { index ->
        if (array[index] != list[index].java) return false
    }
    return true
}

/**
 * 生成方法的可读签名，用于日志排查。
 *
 * @return 方法签名
 * @author Joker.X
 */
private fun Method.simpleString(): String =
    "${name}(${parameterTypes.joinToString(",") { it.name }}):${returnType.name}"
