package my.reviewing.reviewing_V2.crawling.dto

data class SelectorValidationResult(
    val platform: String,
    val valid: Boolean,
    val testUrl: String,
    val selectors: List<SelectorCheckResult>,
    val error: String? = null
)

data class SelectorCheckResult(
    val selector: String,
    val found: Boolean,
    val count: Int = 0
)
