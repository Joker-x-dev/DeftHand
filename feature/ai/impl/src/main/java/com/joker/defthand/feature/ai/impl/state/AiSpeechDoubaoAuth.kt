package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.api.datastore.AiDoubaoSpeechConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings

/**
 * 按编辑方向修改豆包鉴权配置。
 *
 * 识别与播报各自保存豆包配置，旧版鉴权开关仅修改当前方向，不读写另一方向的设置。
 *
 * @param direction 当前设置页的编辑方向
 * @param transform 当前方向的豆包配置变换
 * @return 只替换当前方向豆包配置的设置
 * @author Joker.X
 */
internal fun AiSpeechSettings.withDoubaoAuth(
    direction: AiSpeechEditDirection,
    transform: (AiDoubaoSpeechConfig) -> AiDoubaoSpeechConfig,
): AiSpeechSettings = when (direction) {
    AiSpeechEditDirection.SYNTHESIS -> copy(doubao = transform(doubao))
    AiSpeechEditDirection.RECOGNITION -> copy(doubaoAsr = transform(doubaoAsr))
}
