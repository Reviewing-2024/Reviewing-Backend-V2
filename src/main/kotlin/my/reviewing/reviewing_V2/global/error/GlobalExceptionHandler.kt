package my.reviewing.reviewing_V2.global.error

import my.reviewing.reviewing_V2.global.api.ApiError
import my.reviewing.reviewing_V2.global.api.ApiResponse
import my.reviewing.reviewing_V2.global.api.FieldErrorDetail
import org.slf4j.LoggerFactory
import org.springframework.http.ResponseEntity
import jakarta.validation.ConstraintViolationException
import org.springframework.web.multipart.MaxUploadSizeExceededException
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.multipart.support.MissingServletRequestPartException
import org.springframework.web.servlet.resource.NoResourceFoundException

@RestControllerAdvice
class GlobalExceptionHandler {

    companion object {
        private val logger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)
    }

    // 의도적인 에러
    @ExceptionHandler(BusinessException::class)
    fun handlerBusiness(e: BusinessException): ResponseEntity<ApiResponse<Unit>> {
        logger.warn("Business exception: ${e.errorCode.code} - ${e.message}")
        val body = ApiResponse.fail(
            ApiError(code = e.errorCode.code, message = e.message)
        )
        return ResponseEntity.status(e.errorCode.status).body(body)
    }

    // @valid 검증실패
    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidation(e: MethodArgumentNotValidException): ResponseEntity<ApiResponse<Unit>> {
        val details = e.bindingResult.fieldErrors.map {
            FieldErrorDetail(
                field = it.field,
                reason = it.defaultMessage?: "invalid"
            )
        }
        logger.warn("Validation failed: ${e.bindingResult.fieldErrors.map { "${it.field}: ${it.defaultMessage}" }}")

        val body = ApiResponse.fail(
            ApiError(
                code = ErrorCode.INVALID_REQUEST.code,
                message = ErrorCode.INVALID_REQUEST.message,
                details = details
            )
        )
        return ResponseEntity.status(ErrorCode.INVALID_REQUEST.status).body(body)
    }

    // @RequestParam @NotBlank 등 단순 파라미터 검증 실패
    @ExceptionHandler(ConstraintViolationException::class)
    fun handleConstraintViolation(e: ConstraintViolationException): ResponseEntity<ApiResponse<Unit>> {
        val details = e.constraintViolations.map {
            FieldErrorDetail(
                field = it.propertyPath.toString(),
                reason = it.message
            )
        }
        logger.warn("Constraint violation: ${e.message}")
        val body = ApiResponse.fail(
            ApiError(code = ErrorCode.INVALID_REQUEST.code, message = ErrorCode.INVALID_REQUEST.message, details = details)
        )
        return ResponseEntity.status(ErrorCode.INVALID_REQUEST.status).body(body)
    }

    // JSON 역직렬화 실패 (필수 필드 누락, 타입 불일치 등)
    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun handleMessageNotReadable(e: HttpMessageNotReadableException): ResponseEntity<ApiResponse<Unit>> {
        logger.warn("Message not readable: ${e.message}")
        val body = ApiResponse.fail(
            ApiError(code = ErrorCode.INVALID_REQUEST.code, message = "요청 형식이 올바르지 않습니다.")
        )
        return ResponseEntity.status(ErrorCode.INVALID_REQUEST.status).body(body)
    }

    // 파일 크기 초과
    @ExceptionHandler(MaxUploadSizeExceededException::class)
    fun handleMaxUploadSize(e: MaxUploadSizeExceededException): ResponseEntity<ApiResponse<Unit>> {
        logger.warn("Max upload size exceeded: ${e.message}")
        val body = ApiResponse.fail(
            ApiError(code = ErrorCode.INVALID_REQUEST.code, message = "파일 크기가 너무 큽니다. 최대 10MB까지 업로드 가능합니다.")
        )
        return ResponseEntity.status(ErrorCode.INVALID_REQUEST.status).body(body)
    }

    // multipart 파일 누락
    @ExceptionHandler(MissingServletRequestPartException::class)
    fun handleMissingPart(e: MissingServletRequestPartException): ResponseEntity<ApiResponse<Unit>> {
        logger.warn("Missing request part: ${e.requestPartName}")
        val body = ApiResponse.fail(
            ApiError(code = ErrorCode.INVALID_REQUEST.code, message = "${e.requestPartName} 파일이 필요합니다.")
        )
        return ResponseEntity.status(ErrorCode.INVALID_REQUEST.status).body(body)
    }

    // 브라우저 자동 요청 (favicon.ico, devtools 등) - 로그 무시
    @ExceptionHandler(NoResourceFoundException::class)
    fun handleNoResourceFound(e: NoResourceFoundException): ResponseEntity<Unit> {
        logger.debug("No resource found: ${e.message}")
        return ResponseEntity.notFound().build()
    }

    // 외부 서비스 (Elasticsearch, OpenAI 등) 연결 실패
    @ExceptionHandler(org.springframework.dao.DataAccessException::class)
    fun handleDataAccess(e: org.springframework.dao.DataAccessException): ResponseEntity<ApiResponse<Unit>> {
        logger.error("Data access error: ${e.javaClass.simpleName} - ${e.message}")
        val body = ApiResponse.fail(
            ApiError(code = ErrorCode.INTERNAL_ERROR.code, message = "데이터 처리 중 오류가 발생했습니다.")
        )
        return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.status).body(body)
    }

    // 500 에러 - 예상치 못한 에러
    @ExceptionHandler(Exception::class)
    fun handleUnexpected(e: Exception): ResponseEntity<ApiResponse<Unit>> {
        logger.error("Unexpected error occurred: ${e.javaClass.simpleName} - ${e.message}", e)

        val body = ApiResponse.fail(
            ApiError(
                code = ErrorCode.INTERNAL_ERROR.code,
                message = ErrorCode.INTERNAL_ERROR.message
            )
        )
        return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.status).body(body)
    }
}