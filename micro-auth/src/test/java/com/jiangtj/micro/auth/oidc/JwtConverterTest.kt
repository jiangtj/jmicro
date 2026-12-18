package com.jiangtj.micro.auth.oidc

import com.jiangtj.micro.auth.context.AuthRequest
import io.github.oshai.kotlinlogging.KotlinLogging
import io.jsonwebtoken.Claims
import io.jsonwebtoken.Header
import io.jsonwebtoken.JwtException
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.Locator
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.mockito.kotlin.mock
import java.security.Key
import java.util.*
import javax.crypto.SecretKey

class JwtConverterTest {

    private val log = KotlinLogging.logger {}

    private val secretKey: SecretKey = Jwts.SIG.HS256.key().build()

    private val testLocator = Locator<Key> { header -> if (header.getKid() == "test-key") secretKey else null }

    private fun requestWithHeader(vararg values: String): AuthRequest {
        val authRequest: AuthRequest = mock()
        `when`(authRequest.getHeaders("Authorization")).thenReturn(values.toList())
        return authRequest
    }

    private fun signToken(kid: String, key: SecretKey = secretKey, expired: Boolean = false): String {
        val now = Date()
        return Jwts.builder()
            .subject("user123")
            .issuer("https://auth.example.com")
            .issuedAt(now)
            .expiration(Date(now.time + if (expired) -3600000 else 3600000))
            .header().add("kid", kid).and()
            .signWith(key)
            .compact()
    }

    @Test
    fun `test convert with valid JWT token`() {
        // 创建有效的 JWT token
        val now = Date()
        val expiry = Date(now.time + 3600000) // 1小时后过期

        val jwt = Jwts.builder()
            .subject("user123")
            .issuer("https://auth.example.com")
            .issuedAt(now)
            .expiration(expiry)
            .claim("preferredUsername", "john_doe")
            .claim("name", "John Doe")
            .claim("picture", "https://example.com/avatar.jpg")
            .claim("type", "user")
            .header().add("kid", "test-key").and()
            .signWith(secretKey)
            .compact()

        log.info { "jwt: $jwt" }

        val converter = JwtConverter(listOf(testLocator))
        val authContext = converter.convert(requestWithHeader("Bearer $jwt"))

        assertNotNull(authContext)
        assertTrue(authContext is JwtAuthContext)
        assertEquals("user123", authContext!!.subject().id)
        assertEquals("john_doe", authContext.subject().name)
        assertEquals("John Doe", authContext.subject().displayName)
        assertEquals("https://example.com/avatar.jpg", authContext.subject().avatar)
        assertEquals("user", authContext.subject().type)
        assertEquals("https://auth.example.com", authContext.subject().issuer)
    }

    @Test
    fun `test convert with invalid JWT token returns null`() {
        val converter = JwtConverter(listOf(testLocator))
        val authContext = converter.convert(requestWithHeader("Bearer invalid.jwt.token"))

        // 非本体系可识别的 JWT，返回 null 让后续转换器继续尝试
        assertNull(authContext)
    }

    @Test
    fun `test convert with opaque bearer token returns null`() {
        val converter = JwtConverter(listOf(testLocator))
        val authContext = converter.convert(requestWithHeader("Bearer opaque-session-token"))

        assertNull(authContext)
    }

    @Test
    fun `test convert with no Authorization header returns null`() {
        val converter = JwtConverter(listOf(testLocator))
        val authContext = converter.convert(requestWithHeader())

        assertNull(authContext)
    }

    @Test
    fun `test convert with multiple Authorization headers returns null`() {
        val converter = JwtConverter(listOf(testLocator))
        val authContext = converter.convert(requestWithHeader("Bearer token1", "Bearer token2"))

        assertNull(authContext)
    }

    @Test
    fun `test convert with non bearer Authorization header returns null`() {
        val converter = JwtConverter(listOf(testLocator))

        assertNull(converter.convert(requestWithHeader("Basic dXNlcjpwYXNz")))
        assertNull(converter.convert(requestWithHeader("Bearer")))
        assertNull(converter.convert(requestWithHeader("Bearer ")))
        assertNull(converter.convert(requestWithHeader("x")))
    }

    @Test
    fun `test convert with JWT token but no matching key returns null`() {
        // 创建 JWT token，但使用不匹配的 kid：不属于当前 locator 体系
        val jwt = signToken("unknown-key")

        val converter = JwtConverter(listOf(testLocator))
        val authContext = converter.convert(requestWithHeader("Bearer $jwt"))

        assertNull(authContext)
    }

    @Test
    fun `test convert with invalid signature returns unLogin`() {
        // kid 命中本体系 locator，但签名密钥错误：明确属于本体系且校验失败
        val otherKey = Jwts.SIG.HS256.key().build()
        val jwt = signToken("test-key", otherKey)

        val converter = JwtConverter(listOf(testLocator))
        val authContext = converter.convert(requestWithHeader("Bearer $jwt"))

        assertNotNull(authContext)
        assertFalse(authContext!!.isLogin())
    }

    @Test
    fun `test convert with expired JWT token returns unLogin`() {
        val jwt = signToken("test-key", expired = true)

        val converter = JwtConverter(listOf(testLocator))
        val authContext = converter.convert(requestWithHeader("Bearer $jwt"))

        assertNotNull(authContext)
        assertFalse(authContext!!.isLogin())
    }

    @Test
    fun `test convert calls claims validator for matched locator`() {
        val jwt = signToken("test-key")

        var validated = false
        val validatingLocator = object : Locator<Key>, JwtClaimsValidator {
            override fun locate(header: Header): Key? = if (header.getKid() == "test-key") secretKey else null
            override fun validate(header: Header, claims: Claims) {
                validated = true
            }
        }

        val converter = JwtConverter(listOf(validatingLocator))
        val authContext = converter.convert(requestWithHeader("Bearer $jwt"))

        assertTrue(validated)
        assertNotNull(authContext)
        assertTrue(authContext!!.isLogin())
    }

    @Test
    fun `test convert rejects token when claims validation fails`() {
        val jwt = signToken("test-key")

        val validatingLocator = object : Locator<Key>, JwtClaimsValidator {
            override fun locate(header: Header): Key? = if (header.getKid() == "test-key") secretKey else null
            override fun validate(header: Header, claims: Claims) {
                throw JwtException("issuer mismatch")
            }
        }

        val converter = JwtConverter(listOf(validatingLocator))
        val authContext = converter.convert(requestWithHeader("Bearer $jwt"))

        assertNotNull(authContext)
        assertFalse(authContext!!.isLogin())
    }
}
