package com.jiangtj.micro.auth.oidc

import com.jiangtj.micro.auth.AuthRequestAttributes
import com.jiangtj.micro.auth.context.AuthContext
import com.jiangtj.micro.auth.context.AuthContextConverter
import com.jiangtj.micro.auth.context.AuthRequest
import io.github.oshai.kotlinlogging.KotlinLogging
import io.jsonwebtoken.JwtParser
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.Locator
import java.security.Key

/**
 * 将 Bearer JWT 转换为鉴权上下文。
 *
 * 转换器契约：
 * - 请求不携带 Bearer 令牌、令牌不是合法 JWT 或没有匹配的 locator 时返回 `null`，交由后续转换器处理；
 * - 命中 locator（明确属于本体系）但验签或声明校验失败时返回 `AuthContext.unLogin()`，终止转换链。
 */
class JwtConverter(private val locators: List<Locator<out Key>>) : AuthContextConverter {

    private val log = KotlinLogging.logger {}

    override fun convert(request: AuthRequest): AuthContext? {
        val token = extractBearerToken(request) ?: return null
        var matchedLocator: Locator<out Key>? = null
        try {
            val parser: JwtParser = Jwts.parser()
                .keyLocator { header ->
                    for (locator in locators) {
                        val key = locator.locate(header)
                        if (key != null) {
                            matchedLocator = locator
                            return@keyLocator key
                        }
                    }
                    throw NoMatchedKeyException()
                }
                .build()
            val claims = parser.parseSignedClaims(token)
            val payload = claims.payload
            (matchedLocator as? JwtClaimsValidator)?.validate(claims.header, payload)
            return JwtAuthContext(payload)
        } catch (e: NoMatchedKeyException) {
            log.debug { "no matched key for jwt" }
            return null
        } catch (e: Exception) {
            if (matchedLocator == null) {
                log.debug { "not a valid jwt for this converter: ${e.message}" }
                return null
            }
            log.debug { "jwt validation failed: ${e.message}" }
            return AuthContext.unLogin()
        }
    }

    private fun extractBearerToken(request: AuthRequest): String? {
        val headers = request.getHeaders(AuthRequestAttributes.TOKEN_HEADER_NAME)
        if (headers.size != 1) {
            return null
        }
        val value = headers[0]
        val prefix = AuthRequestAttributes.TOKEN_HEADER_PREFIX
        if (!value.startsWith(prefix)) {
            return null
        }
        return value.substring(prefix.length).trim().ifEmpty { null }
    }

    private class NoMatchedKeyException : RuntimeException("no matched key")
}
