package com.joker.defthand.feature.ai.impl.runtime.browser
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 浏览器动作脚本。
 *
 * 每个动作都返回结构化对象，由 [BrowserDomScripts.wrap] 统一包装为 {ok, value} 信封。
 * 选择器与输入文本一律通过 [BrowserDomScripts.literal] 编码，网页内容与用户输入都不能跳出
 * 字符串上下文；所有输出都有字段与节点上限。
 *
 * @author Joker.X
 */
internal object BrowserDomActions {

    /** 向上滚动方向。 */
    const val DIRECTION_UP = "up"

    /** 向下滚动方向。 */
    const val DIRECTION_DOWN = "down"

    /** 可交互元素默认选择器。 */
    private const val INTERACTIVE_SELECTOR =
        "a,button,input,textarea,select,[role=\"button\"],[role=\"link\"],[contenteditable=\"true\"],[tabindex]"

    /**
     * 提取可读正文。
     *
     * @param offset 正文起始字符偏移
     * @param maxChars 本页最大字符数
     * @return 动作脚本
     * @author Joker.X
     */
    fun readable(offset: Int, maxChars: Int): String = """
        var target = readableTarget();
        if (!target || !visible(target)) throw new Error('TARGET_NOT_VISIBLE');
        var state = markdownState();
        emitMarkdown(target, 0, state);
        var markdown = cleanBlock(state.parts.join(''), MAX_DOCUMENT_CHARS);
        var total = markdown.length;
        var start = Math.min($offset, total);
        var end = Math.min(start + $maxChars, total);
        return {
          text: markdown.slice(start, end),
          text_length: total,
          returned_chars: end - start,
          offset: start,
          next_offset: end < total ? end : null,
          truncated: end < total || state.truncated,
          source_truncated: state.truncated,
          visited_nodes: state.visited,
          selector_used: selectorFor(target),
          language: cleanInline(document.documentElement.lang, 32) || null,
          canonical_url: (function() {
            var item = document.querySelector('link[rel="canonical"]');
            return item ? absoluteUrl(item.getAttribute('href')) : null;
          })()
        };
    """.trimIndent()

    /**
     * 提取可见文本。
     *
     * @param selector 目标选择器，null 表示整页
     * @param offset 文本起始字符偏移
     * @param maxChars 本页最大字符数
     * @return 动作脚本
     * @author Joker.X
     */
    fun text(selector: String?, offset: Int, maxChars: Int): String {
        val selectorLiteral = selector?.let(BrowserDomScripts::literal) ?: "null"
        return """
        var selector = $selectorLiteral;
        var target = null;
        if (selector) {
          var matches = document.querySelectorAll(selector);
          for (var index = 0; index < matches.length && index < 2000; index++) {
            if (visible(matches[index])) { target = matches[index]; break; }
          }
        } else {
          target = document.body || document.documentElement;
        }
        if (!target || !visible(target)) throw new Error('TARGET_NOT_VISIBLE');
        var collected = collectVisibleText(target, MAX_DOCUMENT_CHARS, 12000);
        var value = collected.text;
        var total = value.length;
        var start = Math.min($offset, total);
        var end = Math.min(start + $maxChars, total);
        return {
          text: value.slice(start, end),
          text_length: total,
          returned_chars: end - start,
          offset: start,
          next_offset: end < total ? end : null,
          truncated: end < total || collected.truncated,
          source_truncated: collected.truncated,
          visited_nodes: collected.nodes,
          selector_used: selector || selectorFor(target)
        };
        """.trimIndent()
    }

    /**
     * 查找可交互元素。
     *
     * @param selector 目标选择器，null 表示使用默认可交互元素集合
     * @return 动作脚本
     * @author Joker.X
     */
    fun findElements(selector: String?): String {
        val selectorLiteral = BrowserDomScripts.literal(selector ?: INTERACTIVE_SELECTOR)
        return """
        var selector = $selectorLiteral;
        var matches = document.querySelectorAll(selector);
        var elements = [];
        var scanned = 0;
        var deadline = Date.now() + 500;
        for (var index = 0; index < matches.length && index < 3000 && elements.length < 16 && Date.now() <= deadline; index++) {
          scanned++;
          if (!visible(matches[index])) continue;
          elements.push(describe(matches[index], deadline));
        }
        return {
          selector_used: selector,
          element_count: elements.length,
          scanned_elements: scanned,
          truncated: scanned < matches.length,
          elements: elements
        };
        """.trimIndent()
    }

    /**
     * 点击元素。
     *
     * @param selector 目标选择器
     * @param coordinateX 视口 X 坐标
     * @param coordinateY 视口 Y 坐标
     * @return 动作脚本
     * @author Joker.X
     */
    fun click(selector: String?, coordinateX: Int?, coordinateY: Int?): String =
        targeted(selector, coordinateX, coordinateY) + """
            target.scrollIntoView({ block: 'center', inline: 'center' });
            var rect = target.getBoundingClientRect();
            var cx = rect.left + rect.width / 2;
            var cy = rect.top + rect.height / 2;
            ['mousemove','mouseover','mousedown','mouseup'].forEach(function(kind) {
              target.dispatchEvent(new MouseEvent(kind, { bubbles: true, cancelable: true, clientX: cx, clientY: cy }));
            });
            target.click();
            return { matched_element: describe(target) };
        """.trimIndent()

    /**
     * 向输入元素写入文本。
     *
     * @param selector 目标选择器
     * @param coordinateX 视口 X 坐标
     * @param coordinateY 视口 Y 坐标
     * @param text 输入文本
     * @param submit 是否提交所在表单
     * @return 动作脚本
     * @author Joker.X
     */
    fun type(
        selector: String?,
        coordinateX: Int?,
        coordinateY: Int?,
        text: String,
        submit: Boolean,
    ): String {
        val textLiteral = BrowserDomScripts.literal(text)
        return targeted(selector, coordinateX, coordinateY) + """
            if (!editable(target)) throw new Error('TARGET_NOT_EDITABLE');
            target.scrollIntoView({ block: 'center', inline: 'center' });
            target.focus();
            var value = $textLiteral;
            if (target.isContentEditable) {
              target.textContent = value;
            } else {
              var prototype = target.tagName.toLowerCase() === 'textarea' ?
                window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
              var setter = Object.getOwnPropertyDescriptor(prototype, 'value');
              if (setter && setter.set) setter.set.call(target, value); else target.value = value;
            }
            target.dispatchEvent(new Event('input', { bubbles: true }));
            target.dispatchEvent(new Event('change', { bubbles: true }));
            if ($submit) {
              var form = target.form || target.closest('form');
              if (form && form.requestSubmit) form.requestSubmit();
              else target.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', bubbles: true }));
            }
            return { matched_element: describe(target), typed_chars: value.length, submitted: $submit };
        """.trimIndent()
    }

    /**
     * 滚动页面或可滚动容器。
     *
     * @param selector 目标选择器，null 表示整页
     * @param direction 滚动方向，up 或 down
     * @param amount 滚动像素
     * @return 动作脚本
     * @author Joker.X
     */
    fun scroll(selector: String?, direction: String, amount: Int): String {
        val selectorLiteral = selector?.let(BrowserDomScripts::literal) ?: "null"
        val delta = if (direction == DIRECTION_UP) -amount else amount
        return """
        var selector = $selectorLiteral;
        var target = selector ? document.querySelector(selector) : (document.scrollingElement || document.documentElement);
        if (!target || (selector && !visible(target))) throw new Error('TARGET_NOT_VISIBLE');
        var delta = $delta;
        var documentTarget = target === document.scrollingElement || target === document.documentElement || target === document.body;
        var before = documentTarget ? window.scrollY : target.scrollTop;
        if (documentTarget) window.scrollBy(0, delta); else target.scrollBy(0, delta);
        var after = documentTarget ? window.scrollY : target.scrollTop;
        return {
          selector_used: selector || selectorFor(target),
          direction: ${BrowserDomScripts.literal(direction)}, amount: $amount, before: before, after: after
        };
        """.trimIndent()
    }

    /**
     * 读取页面信息。
     *
     * @return 动作脚本
     * @author Joker.X
     */
    fun pageInfo(): String = """
        var canonical = document.querySelector('link[rel="canonical"]');
        return {
          viewport_width: window.innerWidth,
          viewport_height: window.innerHeight,
          content_width: Math.min(200000, Math.max(document.body ? document.body.scrollWidth : 0, document.documentElement.scrollWidth)),
          content_height: Math.min(200000, Math.max(document.body ? document.body.scrollHeight : 0, document.documentElement.scrollHeight)),
          scroll_x: window.scrollX || 0,
          scroll_y: window.scrollY || 0,
          title: cleanInline(document.title, 300) || null,
          language: cleanInline(document.documentElement.lang, 32) || null,
          canonical_url: canonical ? absoluteUrl(canonical.getAttribute('href')) : null
        };
    """.trimIndent()

    /**
     * 查询元素当前状态。
     *
     * @param selector 目标选择器
     * @return 动作脚本
     * @author Joker.X
     */
    fun selectorState(selector: String): String = """
        var matches = document.querySelectorAll(${BrowserDomScripts.literal(selector)});
        var target = null;
        for (var index = 0; index < matches.length && index < 2000; index++) {
          if (visible(matches[index])) { target = matches[index]; break; }
        }
        return { found: !!target, visible: !!target, enabled: target ? enabled(target) : false };
    """.trimIndent()

    /**
     * 生成目标解析前缀。
     *
     * @param selector 目标选择器
     * @param coordinateX 视口 X 坐标
     * @param coordinateY 视口 Y 坐标
     * @return 目标解析脚本
     * @author Joker.X
     */
    private fun targeted(selector: String?, coordinateX: Int?, coordinateY: Int?): String {
        val selectorLiteral = selector?.let(BrowserDomScripts::literal) ?: "null"
        val xLiteral = coordinateX?.toString() ?: "null"
        val yLiteral = coordinateY?.toString() ?: "null"
        return "var target = resolveTarget($selectorLiteral, $xLiteral, $yLiteral);\n"
    }
}
