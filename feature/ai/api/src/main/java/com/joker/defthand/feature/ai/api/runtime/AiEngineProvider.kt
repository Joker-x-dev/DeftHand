package com.joker.defthand.feature.ai.api.runtime

import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.ModelCapabilities

/**
 * 推理引擎提供者契约。
 *
 * 按当前设置返回生效的推理引擎：启用端侧模型且模型已下载时返回本地引擎，否则返回云端引擎。
 * 规则编辑等跨模块能力只依赖本契约，不感知具体引擎实现。
 *
 * @author Joker.X
 */
interface AiEngineProvider {

    /**
     * 返回当前生效的推理引擎。
     *
     * @return 推理引擎
     * @author Joker.X
     */
    fun current(): AiInferenceEngine

    /**
     * 返回当前生效模型的能力声明。
     *
     * @return 模型能力
     * @author Joker.X
     */
    fun capabilities(): ModelCapabilities

    /**
     * 当前是否使用端侧模型。
     *
     * @return 使用端侧模型时为 true
     * @author Joker.X
     */
    fun isLocalActive(): Boolean

    /**
     * 当前选中的端侧模型。
     *
     * @return 模型，未选择时为 null
     * @author Joker.X
     */
    fun activeLocalModel(): LocalModel?
}
