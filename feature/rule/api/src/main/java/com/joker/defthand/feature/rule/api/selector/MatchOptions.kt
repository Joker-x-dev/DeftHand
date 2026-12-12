package com.joker.defthand.feature.rule.api.selector


public data class MatchOptions(
    val fastQuery: Boolean = false,
) {
    public companion object {
        public val default: MatchOptions = MatchOptions()
    }
}
