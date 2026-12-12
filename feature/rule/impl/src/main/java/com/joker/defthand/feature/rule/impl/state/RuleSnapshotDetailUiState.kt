package com.joker.defthand.feature.rule.impl.state

import com.joker.defthand.feature.rule.api.model.RuleSnapshotRow

/**
 * 快照详情页面状态。
 *
 * @param snapshot 快照内容，已被删除时为空
 * @author Joker.X
 */
data class RuleSnapshotDetailUiState(
    val snapshot: RuleSnapshotRow? = null,
)
