package com.jiangtj.micro.auth.oidc

import com.jiangtj.micro.auth.context.AuthRequest
import com.sun.net.httpserver.HttpServer
import io.jsonwebtoken.Claims
import io.jsonwebtoken.Header
import io.jsonwebtoken.JwtException
import io.jsonwebtoken.Jwts
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.mockito.kotlin.mock
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.ResponseCreator
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withServerError
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient
import java.net.InetSocketAddress
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.time.Duration
import java.util.Base64
import java.util.Date
import java.util.concurrent.Executors

class OidcLocatorTest {

    private lateinit var oidcLocator: OidcLocator
    private lateinit var oidcClient: OidcClient
    private lateinit var restClient: RestClient

    private val keyPair: KeyPair = KeyPairGenerator.getInstance("RSA").apply {
        initialize(2048)
    }.generateKeyPair()

    @BeforeEach
    fun setUp() {
        oidcClient = mock<OidcClient>()
        restClient = mock<RestClient>()
        oidcLocator = OidcLocator(listOf(oidcClient))
    }

    @Test
    fun `test OidcLocator with empty oidc clients returns null`() {
        val locator = OidcLocator(emptyList())
        val header: Header = mock()
        `when`(header["kid"]).thenReturn("test-kid")

        val result = locator.locate(header)
        assertNull(result)
    }

    @Test
    fun `test OidcLocator locate with invalid kid returns null`() {
        val header: Header = mock()
        `when`(header["kid"]).thenReturn(null)

        val result = oidcLocator.locate(header)
        assertNull(result)
    }

    @Test
    fun `test match with ALWAYS matcher style`() {
        val client = OidcProperties().apply {
            matcherStyle = MatcherStyle.ALWAYS
        }

        assertTrue(oidcLocator.match(client, "any-kid"))
    }

    @Test
    fun `test match with PREFIX matcher style`() {
        val client = OidcProperties().apply {
            matcherStyle = MatcherStyle.PREFIX
            pattern = "test-"
        }

        assertTrue(oidcLocator.match(client, "test-kid"))
        assertFalse(oidcLocator.match(client, "other-kid"))
    }

    @Test
    fun `test match with REGEX matcher style`() {
        val client = OidcProperties().apply {
            matcherStyle = MatcherStyle.REGEX
            pattern = "^test-.*$"
        }

        assertTrue(oidcLocator.match(client, "test-kid"))
        assertFalse(oidcLocator.match(client, "other-kid"))
    }

    @Test
    fun `test match with ANT matcher style`() {
        val client = OidcProperties().apply {
            matcherStyle = MatcherStyle.ANT
            pattern = "/api/**"
        }

        assertTrue(oidcLocator.match(client, "/api/users"))
        assertFalse(oidcLocator.match(client, "/other/users"))
    }

    @Test
    fun `test handle with jwks uri`() {
        val client = OidcProperties().apply {
            jwksUri = "https://example.com/jwks"
        }

        // 由于 RestClient 的模拟比较复杂，这里主要测试 match 和 locate 的逻辑
        val header: Header = mock()
        `when`(header["kid"]).thenReturn("non-matching-kid")

        val result = oidcLocator.locate(header)
        assertNull(result)
    }

    private fun validationLocator(
        issuer: String? = "https://issuer.example.com",
        audience: String? = "test-client"
    ): OidcLocator {
        val client = OidcProperties().apply {
            this.issuer = issuer
            this.audience = audience
            matcherStyle = MatcherStyle.ALWAYS
        }
        return OidcLocator(listOf(client))
    }

    private fun claims(
        issuer: String? = "https://issuer.example.com",
        subject: String? = "user123",
        audience: String? = "test-client",
        expiration: Date? = Date(System.currentTimeMillis() + 3600000),
        issuedAt: Date? = Date(),
        notBefore: Date? = null,
    ): Claims {
        val builder = Jwts.claims()
        issuer?.let { builder.issuer(it) }
        subject?.let { builder.subject(it) }
        audience?.let { builder.audience().add(it).and() }
        expiration?.let { builder.expiration(it) }
        issuedAt?.let { builder.issuedAt(it) }
        notBefore?.let { builder.notBefore(it) }
        return builder.build()
    }

    private fun kidHeader(kid: String = "test-kid"): Header = mock<Header>().also {
        `when`(it["kid"]).thenReturn(kid)
    }

    @Test
    fun `test validate accepts token with matching issuer audience and required claims`() {
        val locator = validationLocator()

        locator.validate(kidHeader(), claims())
    }

    @Test
    fun `test validate rejects token with wrong issuer`() {
        val locator = validationLocator()

        assertThrows(JwtException::class.java) {
            locator.validate(kidHeader(), claims(issuer = "https://evil.example.com"))
        }
    }

    @Test
    fun `test validate rejects token without issuer claim`() {
        val locator = validationLocator()

        assertThrows(JwtException::class.java) {
            locator.validate(kidHeader(), claims(issuer = null))
        }
    }

    @Test
    fun `test validate rejects token when issuer is not configured`() {
        val locator = validationLocator(issuer = null)

        assertThrows(JwtException::class.java) {
            locator.validate(kidHeader(), claims())
        }
    }

    @Test
    fun `test validate rejects token with wrong audience`() {
        val locator = validationLocator()

        assertThrows(JwtException::class.java) {
            locator.validate(kidHeader(), claims(audience = "other-client"))
        }
    }

    @Test
    fun `test validate rejects token without audience when audience is configured`() {
        val locator = validationLocator()

        assertThrows(JwtException::class.java) {
            locator.validate(kidHeader(), claims(audience = null))
        }
    }

    @Test
    fun `test validate accepts token without audience when audience is not configured`() {
        val locator = validationLocator(audience = null)

        locator.validate(kidHeader(), claims(audience = null))
    }

    @Test
    fun `test validate rejects token without subject`() {
        val locator = validationLocator()

        assertThrows(JwtException::class.java) {
            locator.validate(kidHeader(), claims(subject = null))
        }
    }

    @Test
    fun `test validate rejects token without expiration`() {
        val locator = validationLocator()

        assertThrows(JwtException::class.java) {
            locator.validate(kidHeader(), claims(expiration = null))
        }
    }

    @Test
    fun `test validate rejects expired token`() {
        val locator = validationLocator()

        assertThrows(JwtException::class.java) {
            locator.validate(kidHeader(), claims(expiration = Date(System.currentTimeMillis() - 1000)))
        }
    }

    @Test
    fun `test validate rejects token without issued-at`() {
        val locator = validationLocator()

        assertThrows(JwtException::class.java) {
            locator.validate(kidHeader(), claims(issuedAt = null))
        }
    }

    @Test
    fun `test validate rejects token issued in the future`() {
        val locator = validationLocator()

        assertThrows(JwtException::class.java) {
            locator.validate(kidHeader(), claims(issuedAt = Date(System.currentTimeMillis() + 3600000)))
        }
    }

    @Test
    fun `test validate rejects token not yet valid`() {
        val locator = validationLocator()

        assertThrows(JwtException::class.java) {
            locator.validate(kidHeader(), claims(notBefore = Date(System.currentTimeMillis() + 3600000)))
        }
    }

    private fun base64Url(bytes: ByteArray): String {
        val unsigned = if (bytes.isNotEmpty() && bytes[0] == 0.toByte()) bytes.copyOfRange(1, bytes.size) else bytes
        return Base64.getUrlEncoder().withoutPadding().encodeToString(unsigned)
    }

    private fun rsaToken(
        issuer: String = "https://issuer.example.com",
        audience: String = "api-client",
        kid: String = "rsa-key"
    ): String {
        val now = Date()
        return Jwts.builder()
            .subject("user123")
            .issuer(issuer)
            .audience().add(audience).and()
            .issuedAt(now)
            .expiration(Date(now.time + 3600000))
            .header().add("kid", kid).and()
            .signWith(keyPair.private)
            .compact()
    }

    private fun setupOidcServer(): Triple<OidcLocator, MockRestServiceServer, OidcProperties> {
        val publicKey = keyPair.public as RSAPublicKey
        val jwks = """
            {"keys":[{"kty":"RSA","kid":"rsa-key","use":"sig","alg":"RS256",
            "n":"${base64Url(publicKey.modulus.toByteArray())}",
            "e":"${base64Url(publicKey.publicExponent.toByteArray())}"}]}
        """.trimIndent()
        val discovery = """
            {"issuer":"https://issuer.example.com","jwks_uri":"https://issuer.example.com/jwks"}
        """.trimIndent()

        val builder = RestClient.builder()
        val server = MockRestServiceServer.bindTo(builder).build()
        val rest = builder.build()
        server.expect(requestTo("https://issuer.example.com/.well-known/openid-configuration"))
            .andRespond(withSuccess(discovery, MediaType.APPLICATION_JSON))
        server.expect(requestTo("https://issuer.example.com/jwks"))
            .andRespond(withSuccess(jwks, MediaType.APPLICATION_JSON))

        val client = OidcProperties().apply {
            openidConfiguration = "https://issuer.example.com/.well-known/openid-configuration"
            this.audience = "api-client"
        }
        return Triple(OidcLocator(listOf(client), rest), server, client)
    }

    @Test
    fun `test JwtConverter accepts token validated by OidcLocator using discovery issuer`() {
        val (locator, server, _) = setupOidcServer()
        val authRequest: AuthRequest = mock()
        `when`(authRequest.getHeaders("Authorization")).thenReturn(listOf("Bearer ${rsaToken()}"))

        val authContext = JwtConverter(listOf(locator)).convert(authRequest)

        assertNotNull(authContext)
        assertTrue(authContext!!.isLogin())
        assertEquals("user123", authContext.subject().id)
        server.verify()
    }

    @Test
    fun `test JwtConverter rejects token with wrong issuer`() {
        val (locator, server, _) = setupOidcServer()
        val authRequest: AuthRequest = mock()
        `when`(authRequest.getHeaders("Authorization"))
            .thenReturn(listOf("Bearer ${rsaToken(issuer = "https://evil.example.com")}"))

        val authContext = JwtConverter(listOf(locator)).convert(authRequest)

        assertNotNull(authContext)
        assertFalse(authContext!!.isLogin())
        server.verify()
    }

    @Test
    fun `test JwtConverter rejects token with wrong audience`() {
        val (locator, server, _) = setupOidcServer()
        val authRequest: AuthRequest = mock()
        `when`(authRequest.getHeaders("Authorization"))
            .thenReturn(listOf("Bearer ${rsaToken(audience = "other-client")}"))

        val authContext = JwtConverter(listOf(locator)).convert(authRequest)

        assertNotNull(authContext)
        assertFalse(authContext!!.isLogin())
        server.verify()
    }

    private fun jwksJson(vararg keys: Pair<String, RSAPublicKey>): String {
        val entries = keys.joinToString(",") { (kid, key) ->
            """{"kty":"RSA","kid":"$kid","use":"sig","alg":"RS256","n":"${base64Url(key.modulus.toByteArray())}","e":"${base64Url(key.publicExponent.toByteArray())}"}"""
        }
        return """{"keys":[$entries]}"""
    }

    private fun serverWithSingleClient(
        client: OidcProperties,
        vararg responses: Pair<String, ResponseCreator>
    ): Pair<OidcLocator, MockRestServiceServer> {
        val builder = RestClient.builder()
        val server = MockRestServiceServer.bindTo(builder).build()
        responses.forEach { (url, creator) ->
            server.expect(requestTo(url)).andRespond(creator)
        }
        return Pair(OidcLocator(listOf(client), builder.build()), server)
    }

    @Test
    fun `test JwtConverter reuses cached discovery and jwks`() {
        val (locator, server, _) = setupOidcServer()
        val authRequest: AuthRequest = mock()
        `when`(authRequest.getHeaders("Authorization")).thenReturn(listOf("Bearer ${rsaToken()}"))
        val converter = JwtConverter(listOf(locator))

        assertTrue(converter.convert(authRequest)?.isLogin() == true)
        assertTrue(converter.convert(authRequest)?.isLogin() == true)
        server.verify()
    }

    @Test
    fun `test unknown kid triggers jwks fetch at most once within refresh interval`() {
        val client = OidcProperties().apply {
            jwksUri = "https://issuer.example.com/jwks"
        }
        val (locator, server) = serverWithSingleClient(
            client,
            "https://issuer.example.com/jwks" to withSuccess(
                jwksJson("rsa-key" to keyPair.public as RSAPublicKey),
                MediaType.APPLICATION_JSON
            )
        )

        assertNull(locator.locate(kidHeader("unknown-1")))
        assertNull(locator.locate(kidHeader("unknown-2")))
        server.verify()
    }

    @Test
    fun `test failed jwks fetch is rate limited`() {
        val client = OidcProperties().apply {
            jwksUri = "https://issuer.example.com/jwks"
        }
        val (locator, server) = serverWithSingleClient(
            client,
            "https://issuer.example.com/jwks" to withServerError()
        )

        assertNull(locator.locate(kidHeader("unknown-1")))
        assertNull(locator.locate(kidHeader("unknown-2")))
        server.verify()
    }

    @Test
    fun `test jwks key cached by one provider is not reused for another provider`() {
        val keyPairB = KeyPairGenerator.getInstance("RSA").apply {
            initialize(2048)
        }.generateKeyPair()
        val publicKeyA = keyPair.public as RSAPublicKey
        val publicKeyB = keyPairB.public as RSAPublicKey
        val clientA = OidcProperties().apply {
            matcherStyle = MatcherStyle.PREFIX
            pattern = "a-"
            jwksUri = "https://a.example.com/jwks"
        }
        val clientB = OidcProperties().apply {
            matcherStyle = MatcherStyle.PREFIX
            pattern = "b-"
            jwksUri = "https://b.example.com/jwks"
        }
        val builder = RestClient.builder()
        val server = MockRestServiceServer.bindTo(builder).build()
        server.expect(requestTo("https://a.example.com/jwks"))
            .andRespond(
                withSuccess(jwksJson("a-1" to publicKeyA, "b-1" to publicKeyA), MediaType.APPLICATION_JSON)
            )
        server.expect(requestTo("https://b.example.com/jwks"))
            .andRespond(withSuccess(jwksJson("b-1" to publicKeyB), MediaType.APPLICATION_JSON))
        val locator = OidcLocator(listOf(clientA, clientB), builder.build())

        val keyA = locator.locate(kidHeader("a-1"))
        assertNotNull(keyA)
        assertArrayEquals(publicKeyA.encoded, keyA!!.encoded)

        val keyB = locator.locate(kidHeader("b-1"))
        assertNotNull(keyB)
        assertArrayEquals(publicKeyB.encoded, keyB!!.encoded)
        server.verify()
    }

    @Test
    fun `test provider failure does not block other providers`() {
        val publicKey = keyPair.public as RSAPublicKey
        val clientA = OidcProperties().apply {
            openidConfiguration = "https://a.example.com/.well-known/openid-configuration"
        }
        val clientB = OidcProperties().apply {
            jwksUri = "https://b.example.com/jwks"
        }
        val builder = RestClient.builder()
        val server = MockRestServiceServer.bindTo(builder).build()
        server.expect(requestTo("https://a.example.com/.well-known/openid-configuration"))
            .andRespond(withServerError())
        server.expect(requestTo("https://b.example.com/jwks"))
            .andRespond(withSuccess(jwksJson("rsa-key" to publicKey), MediaType.APPLICATION_JSON))
        val locator = OidcLocator(listOf(clientA, clientB), builder.build())

        val key = locator.locate(kidHeader("rsa-key"))
        assertNotNull(key)
        assertArrayEquals(publicKey.encoded, key!!.encoded)
        server.verify()
    }

    @Test
    fun `test jwk without kid is skipped without aborting others`() {
        val publicKey = keyPair.public as RSAPublicKey
        val n = base64Url(publicKey.modulus.toByteArray())
        val e = base64Url(publicKey.publicExponent.toByteArray())
        val jwks = """
            {"keys":[
              {"kty":"RSA","use":"sig","alg":"RS256","n":"$n","e":"$e"},
              {"kty":"RSA","kid":"rsa-key","use":"sig","alg":"RS256","n":"$n","e":"$e"}
            ]}
        """.trimIndent()
        val client = OidcProperties().apply {
            jwksUri = "https://issuer.example.com/jwks"
        }
        val (locator, server) = serverWithSingleClient(
            client,
            "https://issuer.example.com/jwks" to withSuccess(jwks, MediaType.APPLICATION_JSON)
        )

        val key = locator.locate(kidHeader("rsa-key"))
        assertNotNull(key)
        assertArrayEquals(publicKey.encoded, key!!.encoded)
        server.verify()
    }

    @Test
    fun `test configureRestClient enforces read timeout`() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val executor = Executors.newCachedThreadPool { r ->
            Thread(r).apply { isDaemon = true }
        }
        server.executor = executor
        server.createContext("/slow") { exchange ->
            try {
                Thread.sleep(1000)
            } catch (_: InterruptedException) {
            }
            exchange.sendResponseHeaders(200, -1)
            exchange.close()
        }
        server.start()
        try {
            val rest = OidcLocator.configureRestClient(
                RestClient.builder(),
                Duration.ofSeconds(1),
                Duration.ofMillis(100)
            ).build()
            val url = "http://127.0.0.1:${server.address.port}/slow"

            assertThrows(ResourceAccessException::class.java) {
                rest.get().uri(url).retrieve().body(String::class.java)
            }
        } finally {
            server.stop(0)
            executor.shutdownNow()
        }
    }
}
