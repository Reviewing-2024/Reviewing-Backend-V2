package my.reviewing.reviewing_V2.global.security

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import my.reviewing.reviewing_V2.global.jwt.JWTUtil
import my.reviewing.reviewing_V2.member.dto.CustomOAuth2User
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpHeaders
import org.springframework.http.ResponseCookie
import org.springframework.security.core.Authentication
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler
import org.springframework.stereotype.Component

@Component
class CustomSuccessHandler(
    private val jwtUtil: JWTUtil,
    @Value("\${app.frontend-url}") private val frontendUrl: String
): SimpleUrlAuthenticationSuccessHandler() {

    override fun onAuthenticationSuccess(
        request: HttpServletRequest,
        response: HttpServletResponse,
        authentication: Authentication
    ) {
        val customUserDetails = authentication.principal as CustomOAuth2User
        val userId = customUserDetails.id

        val refreshToken = jwtUtil.createRefreshToken(userId)
        val cookie = ResponseCookie.from("refresh", refreshToken)
            .maxAge(24L * 60 * 60)
            .path("/")
            .httpOnly(true)
            .secure(frontendUrl.startsWith("https"))
            .sameSite("Lax")
            .build()
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString())
        response.sendRedirect("$frontendUrl/login/redirect")
    }
}