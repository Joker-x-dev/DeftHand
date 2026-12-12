package com.joker.defthand.feature.rule.impl.editor.domain

/**
 * 新建对象时的默认名称生成器。
 *
 * 新建订阅、规则组、规则时名称允许留空，但留空的对象在列表里无法辨认，也不便于后续引用。
 * 这里统一在**首次创建**时为它补一个可读的默认名称（例如「订阅 1」「规则 2」），
 * 用户可以随后改名；已经创建过的对象即使名称被清空也不再自动补，避免"清不掉"。
 *
 * @author Joker.X
 */
object RuleDraftNaming {

    /**
     * 生成一个当前容器内未被占用的默认名称。
     *
     * 取"最小未使用的正整数"：删掉 2 之后再新建仍会拿到 2，比"最大值 + 1"更符合直觉。
     *
     * @param format 名称模板，入参为序号，例如 `订阅 %1$d` 的解析结果
     * @param existing 当前容器内已存在的名称，允许为空与空字符串
     * @return 默认名称；模板解析结果为空时返回空字符串（调用方需自行兜底）
     * @author Joker.X
     */
    fun nextName(format: (Int) -> String, existing: Collection<String?>): String {
        val used = existing
            .mapNotNull { name -> name?.trim()?.takeIf(String::isNotEmpty) }
            .toSet()
        var index = 1
        while (true) {
            val candidate = format(index)
            if (candidate.isEmpty()) return candidate
            if (candidate !in used) return candidate
            index++
        }
    }
}
