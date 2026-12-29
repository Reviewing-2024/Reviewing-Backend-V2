package my.reviewing.reviewing_V2.crawling.service

import com.fasterxml.jackson.databind.ObjectMapper
import my.reviewing.reviewing_V2.crawling.dto.SelectorCheckResult
import my.reviewing.reviewing_V2.crawling.dto.SelectorValidationResult
import my.reviewing.reviewing_V2.global.slack.SlackService
import org.openqa.selenium.By
import org.openqa.selenium.JavascriptExecutor
import org.openqa.selenium.WebDriver
import org.openqa.selenium.chrome.ChromeDriver
import org.openqa.selenium.chrome.ChromeOptions
import org.openqa.selenium.support.ui.WebDriverWait
import org.slf4j.LoggerFactory
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Service
import org.springframework.web.client.RestTemplate
import java.time.Duration

@Service
class SelectorValidationService(
    private val slackService: SlackService,
    private val objectMapper: ObjectMapper
) {

    private val log = LoggerFactory.getLogger(javaClass)

    private val platformValidators = mapOf(
        "inflearn" to ::validateInflearn,
        "codeit" to ::validateCodeit,
        "fastcampus" to ::validateFastcampus,
        "codingapple" to ::validateCodingapple,
        "nomadcoders" to ::validateNomadcoders
    )

    fun validateAll(): List<SelectorValidationResult> {
        val results = platformValidators.map { (name, validator) ->
            try {
                validator()
            } catch (e: Exception) {
                log.error("{} 셀렉터 검증 중 예외: {}", name, e.message)
                SelectorValidationResult(
                    platform = name,
                    valid = false,
                    testUrl = "",
                    selectors = emptyList(),
                    error = e.message
                )
            }
        }

        val failures = results.filter { !it.valid }
        if (failures.isNotEmpty()) {
            slackService.sendSelectorValidationAlert(failures)
        }

        return results
    }

    fun validate(platform: String): SelectorValidationResult {
        val validator = platformValidators[platform.lowercase()]
            ?: return SelectorValidationResult(
                platform = platform,
                valid = false,
                testUrl = "",
                selectors = emptyList(),
                error = "지원하지 않는 플랫폼: $platform (지원: ${platformValidators.keys.joinToString()})"
            )

        val result = try {
            validator()
        } catch (e: Exception) {
            log.error("{} 셀렉터 검증 중 예외: {}", platform, e.message)
            SelectorValidationResult(
                platform = platform,
                valid = false,
                testUrl = "",
                selectors = emptyList(),
                error = e.message
            )
        }

        if (!result.valid) {
            slackService.sendSelectorValidationAlert(listOf(result))
        }

        return result
    }

    private fun validateInflearn(): SelectorValidationResult {
        val testUrl = "https://www.inflearn.com/courses/it-programming/web-dev?types=ONLINE&page_number=1"
        val selectors = mapOf(
            "COURSE_ITEM" to "li:has(a[href*='/course/'])",
            "TITLE" to "p.mantine-fcy4ne",
            "TEACHER" to "p.mantine-aiouth",
            "THUMBNAIL" to "div.mantine-AspectRatio-root",
            "PAGINATION" to "button.mantine-next-Pagination-control"
        )
        return validateWithSelenium("inflearn", testUrl, selectors, waitForSelector = selectors["COURSE_ITEM"]!!)
    }

    private fun validateCodeit(): SelectorValidationResult {
        val testUrl = "https://www.codeit.kr/explore?categorySlug=basic&page=1"
        val selectors = mapOf(
            "COURSE_GRID" to "[class*='TopicList'][class*='grid']",
            "COURSE_CARD" to "[class*='TopicCommonCard'][class*='container']",
            "COURSE_TITLE" to "p[class*='TopicCommonCard'][class*='title']",
            "PAGINATION_PAGE" to "button[class*='Pagination'][class*='page']"
        )
        return validateWithSelenium("codeit", testUrl, selectors, waitForSelector = selectors["COURSE_GRID"]!!)
    }

    private fun validateFastcampus(): SelectorValidationResult {
        val testUrl = "https://fastcampus.co.kr/categories/dev"
        val selectors = mapOf(
            "COURSE_LIST" to "[class*='InfinityCourse'][class*='infinityCourse']",
            "COURSE_CARD" to "[class*='CourseCard'][class*='courseCardContainer']",
            "IMAGE_LINK" to "a[class*='CourseCard'][class*='courseCardImageWrapper']",
            "THUMBNAIL" to "a[class*='CourseCard'][class*='courseCardImageWrapper'] img",
            "TITLE" to "span[class*='CourseCard'][class*='courseCardTitle']"
        )
        return validateWithSelenium("fastcampus", testUrl, selectors, waitForSelector = selectors["COURSE_LIST"]!!)
    }

    private fun validateCodingapple(): SelectorValidationResult {
        val testUrl = "https://codingapple.com/all-courses/"
        val selectors = mapOf(
            "COURSE_LIST" to "ul#course-list",
            "COURSE_ITEM" to "li.course_single_item",
            "AVATAR_LINK" to "div.item-avatar a",
            "THUMBNAIL" to "div.item-avatar a img",
            "TITLE" to "div.item-title a"
        )
        return validateWithSelenium("codingapple", testUrl, selectors, waitForSelector = selectors["COURSE_LIST"]!!)
    }

    private fun validateNomadcoders(): SelectorValidationResult {
        val testUrl = "https://nomadcoders.co/courses"
        log.info("노마드코더 셀렉터 검증: {}", testUrl)

        return try {
            val headers = HttpHeaders().apply {
                set("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                set("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            }
            val response = RestTemplate().exchange(testUrl, HttpMethod.GET, HttpEntity<Void>(headers), String::class.java)
            val html = response.body ?: return failResult("nomadcoders", testUrl, "응답 body가 null")

            val checks = mutableListOf<SelectorCheckResult>()

            // __NEXT_DATA__ 존재 확인
            val hasNextData = html.contains("__NEXT_DATA__")
            checks.add(SelectorCheckResult("__NEXT_DATA__ script tag", hasNextData, if (hasNextData) 1 else 0))

            if (hasNextData) {
                val startIndex = html.indexOf("__NEXT_DATA__")
                val jsonStart = html.indexOf("{", startIndex)
                val jsonEnd = html.indexOf("</script>", jsonStart)
                if (jsonStart != -1 && jsonEnd != -1) {
                    val jsonData = html.substring(jsonStart, jsonEnd).trim()
                    val root = objectMapper.readTree(jsonData)
                    val apolloState = root.path("props").path("pageProps").path("__APOLLO_STATE__")

                    val hasApollo = !apolloState.isMissingNode
                    checks.add(SelectorCheckResult("__APOLLO_STATE__", hasApollo, if (hasApollo) 1 else 0))

                    if (hasApollo) {
                        val courseKeys = apolloState.fieldNames().asSequence().filter { it.startsWith("course:") }.toList()
                        checks.add(SelectorCheckResult("course:* keys", courseKeys.isNotEmpty(), courseKeys.size))
                    }
                } else {
                    checks.add(SelectorCheckResult("JSON extraction", false, 0))
                }
            }

            val valid = checks.all { it.found }
            log.info("노마드코더 검증 완료: valid={}, checks={}", valid, checks)

            SelectorValidationResult(
                platform = "nomadcoders",
                valid = valid,
                testUrl = testUrl,
                selectors = checks
            )
        } catch (e: Exception) {
            log.error("노마드코더 검증 실패: {}", e.message)
            failResult("nomadcoders", testUrl, e.message)
        }
    }

    private fun validateWithSelenium(
        platform: String,
        testUrl: String,
        selectors: Map<String, String>,
        waitForSelector: String
    ): SelectorValidationResult {
        log.info("{} 셀렉터 검증: {}", platform, testUrl)

        val driver = createDriver()
        try {
            driver.get(testUrl)

            // document.readyState 대기
            val wait = WebDriverWait(driver, Duration.ofSeconds(30))
            wait.until { d ->
                (d as JavascriptExecutor).executeScript("return document.readyState") == "complete"
            }

            // 주요 셀렉터 렌더링 대기
            try {
                wait.until { d -> d.findElements(By.cssSelector(waitForSelector)).isNotEmpty() }
            } catch (_: Exception) {
                log.warn("{}: 메인 셀렉터 렌더링 타임아웃 ({})", platform, waitForSelector)
            }

            // 스크롤 (CSR 대응)
            val jsExec = driver as JavascriptExecutor
            repeat(3) {
                jsExec.executeScript("window.scrollTo(0, document.body.scrollHeight)")
                Thread.sleep(800)
            }

            // 각 셀렉터 체크
            val checks = selectors.map { (name, selector) ->
                val elements = driver.findElements(By.cssSelector(selector))
                SelectorCheckResult(
                    selector = "$name ($selector)",
                    found = elements.isNotEmpty(),
                    count = elements.size
                )
            }

            val valid = checks.all { it.found }
            log.info("{} 검증 완료: valid={}, checks={}", platform, valid, checks.map { "${it.selector}: ${it.count}" })

            return SelectorValidationResult(
                platform = platform,
                valid = valid,
                testUrl = testUrl,
                selectors = checks
            )
        } catch (e: Exception) {
            log.error("{} 검증 실패: {}", platform, e.message)
            return failResult(platform, testUrl, e.message)
        } finally {
            try { driver.quit() } catch (_: Exception) {}
        }
    }

    private fun createDriver(): WebDriver {
        val options = ChromeOptions().apply {
            addArguments("--headless=new")
            addArguments("--no-sandbox")
            addArguments("--disable-gpu")
            addArguments("--disable-dev-shm-usage")
            addArguments("--disable-popup-blocking")
            addArguments("--disable-notifications")
            addArguments("--disable-blink-features=AutomationControlled")
            addArguments("--window-size=1920,1080")
            addArguments("user-agent=Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
        }
        return ChromeDriver(options)
    }

    private fun failResult(platform: String, testUrl: String, error: String?): SelectorValidationResult {
        return SelectorValidationResult(
            platform = platform,
            valid = false,
            testUrl = testUrl,
            selectors = emptyList(),
            error = error
        )
    }
}
