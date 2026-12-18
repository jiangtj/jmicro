package com.jiangtj.micro.auth.oidc

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.jiangtj.micro.common.JsonUtils
import io.github.oshai.kotlinlogging.KotlinLogging
import io.jsonwebtoken.Claims
import io.jsonwebtoken.Header
import io.jsonwebtoken.JwtException
import io.jsonwebtoken.Locator
import io.jsonwebtoken.security.Jwks
import org.springframework.core.annotation.Order
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.util.AntPathMatcher
import org.springframework.web.client.RestClient
import org.springframework.web.client.body
import java.net.http.HttpClient
import java.security.Key
import java.time.Duration
import java.util.Date
import java.util.concurrent.TimeUnit

private val log = KotlinLogging.logger {}

const val ORDER: Int = 10000

@Order(ORDER)
class OidcLocator(
    oidcProvider: List<OidcClient>,
    val rest: RestClient = defaultRestClient()
) : Locator<Key>, JwtClaimsValidator {

    data class OICF(
        val issuer: String? = null,
        val jwks_uri: String? = null
    )

    data class JwksSet(
        val keys: List<*>
    )

    private val jwksParser = Jwks.parser().build()

    private val providers: List<ProviderState> = oidcProvider.map { ProviderState(it) }

    override fun locate(header: Header): Key? {
        val kid = header.getKid() ?: return null

        var matched = false
        for (provider in providers) {
            if (!match(provider.oidc, kid)) {
                continue
            }
            matched = true
            log.debug { "matched oidc configuration: ${provider.oidc}" }
            val key = try {
                provider.resolveKey(kid)
            } catch (e: Exception) {
                log.warn { "failed to load jwks for oidc kid: $kid, ${e.message}" }
                null
            }
            if (key != null) {
                return key
            }
            log.debug { "no key for oidc kid: $kid" }
        }
        if (matched) {
            log.debug { "no matched oidc key for kid: $kid" }
        } else {
            log.debug { "no matched oidc for kid: $kid" }
        }
        return null
    }

    /**
     * 校验令牌的 issuer / audience 与必填声明。
     * 在签名校验通过后由 `JwtConverter` 调用。
     */
    override fun validate(header: Header, claims: Claims) {
        val kid = header.getKid() ?: throw JwtException("missing kid")
        val provider = providers.firstOrNull { match(it.oidc, kid) && it.cachedKey(kid) != null }
            ?: providers.firstOrNull { match(it.oidc, kid) }
            ?: throw JwtException("no matched oidc for kid: $kid")

        val expectedIssuer = provider.resolveIssuer()
            ?: throw JwtException("no issuer configured for oidc kid: $kid")
        val issuer = claims.issuer
        if (issuer.isNullOrBlank() || issuer != expectedIssuer) {
            throw JwtException("issuer mismatch: expected '$expectedIssuer', got '$issuer'")
        }

        val expectedAudience = provider.oidc.audience
        if (!expectedAudience.isNullOrBlank() && claims.audience?.contains(expectedAudience) != true) {
            throw JwtException("audience mismatch: expected '$expectedAudience', got ${claims.audience}")
        }

        if (claims.subject.isNullOrBlank()) {
            throw JwtException("missing subject")
        }

        val now = Date()
        val expiration = claims.expiration ?: throw JwtException("missing expiration")
        if (expiration.before(now)) {
            throw JwtException("token expired at $expiration")
        }
        val issuedAt = claims.issuedAt ?: throw JwtException("missing issued-at")
        if (issuedAt.after(now)) {
            throw JwtException("token issued in the future: $issuedAt")
        }
        claims.notBefore?.let {
            if (it.after(now)) {
                throw JwtException("token not valid before $it")
            }
        }
    }

    fun match(oidc: OidcClient, kid: String): Boolean {
        if (oidc.matcherStyle == MatcherStyle.ALWAYS) {
            return true
        }
        if (oidc.matcherStyle == MatcherStyle.ANT) {
            return AntPathMatcher(oidc.pathSeparator).match(oidc.pattern, kid)
        }
        if (oidc.matcherStyle == MatcherStyle.REGEX) {
            return oidc.pattern.toRegex().matches(kid)
        }
        if (oidc.matcherStyle == MatcherStyle.PREFIX) {
            return kid.startsWith(oidc.pattern)
        }
        return false
    }

    /**
     * 每个 OIDC provider 独立的 discovery / JWKS 缓存与限流状态，
     * 避免不同 provider 之间共享 kid 缓存、失败或限流互相影响。
     */
    private inner class ProviderState(val oidc: OidcClient) {

        private val discoveryCache: Cache<String, OICF> = Caffeine.newBuilder()
            .maximumSize(MAX_CACHED_DISCOVERY)
            .expireAfterWrite(DISCOVERY_CACHE_TTL.toNanos(), TimeUnit.NANOSECONDS)
            .build()

        private val keyCache: Cache<String, Key> = Caffeine.newBuilder()
            .maximumSize(MAX_CACHED_KEYS)
            .expireAfterWrite(KEY_CACHE_TTL.toNanos(), TimeUnit.NANOSECONDS)
            .build()

        private val jwksLock = Any()
        private val discoveryLock = Any()

        @Volatile
        private var lastJwksFetchNanos: Long? = null

        @Volatile
        private var lastDiscoveryFetchNanos: Long? = null

        fun cachedKey(kid: String): Key? = keyCache.getIfPresent(kid)

        fun resolveKey(kid: String): Key? {
            keyCache.getIfPresent(kid)?.let { return it }
            synchronized(jwksLock) {
                keyCache.getIfPresent(kid)?.let { return it }
                val now = System.nanoTime()
                val last = lastJwksFetchNanos
                if (last != null && now - last < MIN_FETCH_INTERVAL_NANOS) {
                    log.debug { "skip jwks fetch for kid: $kid, rate limited" }
                    return null
                }
                lastJwksFetchNanos = now
                val jwksUri = resolveJwksUri()
                if (jwksUri == null) {
                    log.debug { "no jwks_uri for oidc: $oidc" }
                    return null
                }
                refreshJwks(jwksUri)
                return keyCache.getIfPresent(kid)
            }
        }

        fun resolveIssuer(): String? {
            val configured = oidc.issuer?.takeIf { it.isNotBlank() }
            val discovered = oidc.openidConfiguration
                ?.let { loadDiscovery(it)?.issuer?.takeIf { issuer -> issuer.isNotBlank() } }
            if (configured != null && discovered != null && configured != discovered) {
                log.warn { "oidc issuer mismatch: configured '$configured', discovered '$discovered'" }
                throw JwtException("oidc issuer mismatch: configured '$configured', discovered '$discovered'")
            }
            return configured ?: discovered
        }

        private fun resolveJwksUri(): String? {
            var jwksUri = oidc.jwksUri
            val openidConfigUri = oidc.openidConfiguration
            if (jwksUri == null && openidConfigUri != null) {
                jwksUri = loadDiscovery(openidConfigUri)?.jwks_uri
            }
            return jwksUri
        }

        private fun loadDiscovery(uri: String): OICF? {
            discoveryCache.getIfPresent(uri)?.let { return it }
            synchronized(discoveryLock) {
                discoveryCache.getIfPresent(uri)?.let { return it }
                val now = System.nanoTime()
                val last = lastDiscoveryFetchNanos
                if (last != null && now - last < MIN_FETCH_INTERVAL_NANOS) {
                    log.debug { "skip oidc discovery fetch, rate limited: $uri" }
                    return null
                }
                lastDiscoveryFetchNanos = now
                return try {
                    val oicf = rest.get().uri(uri)
                        .retrieve()
                        .body<OICF>()
                    log.debug { "oidc configuration: $oicf" }
                    if (oicf != null) {
                        discoveryCache.put(uri, oicf)
                    }
                    oicf
                } catch (e: Exception) {
                    log.warn { "failed to fetch oidc configuration from $uri: ${e.message}" }
                    null
                }
            }
        }

        private fun refreshJwks(jwksUri: String) {
            try {
                val jwks = rest.get().uri(jwksUri)
                    .retrieve()
                    .body<JwksSet>()
                if (jwks == null) {
                    log.debug { "empty jwks response from $jwksUri" }
                    return
                }
                val keys = HashMap<String, Key>()
                jwks.keys.forEach { key ->
                    try {
                        val parse = jwksParser.parse(JsonUtils.toJson(key))
                        val fetchKid = parse["kid"] as? String
                        if (fetchKid.isNullOrBlank()) {
                            log.debug { "skip jwk without kid" }
                            return@forEach
                        }
                        val fetchKey = parse.toKey()
                        log.debug { "oidc key: $parse" }
                        keys[fetchKid] = fetchKey
                    } catch (e: Exception) {
                        log.debug { "skip invalid jwk: ${e.message}" }
                    }
                }
                keyCache.putAll(keys)
                keyCache.asMap().keys.filter { it !in keys }.forEach { keyCache.invalidate(it) }
            } catch (e: Exception) {
                log.warn { "failed to fetch jwks from $jwksUri: ${e.message}" }
            }
        }
    }

    companion object {
        val DEFAULT_CONNECT_TIMEOUT: Duration = Duration.ofSeconds(2)
        val DEFAULT_READ_TIMEOUT: Duration = Duration.ofSeconds(5)
        val MIN_FETCH_INTERVAL: Duration = Duration.ofSeconds(10)
        val KEY_CACHE_TTL: Duration = Duration.ofHours(1)
        val DISCOVERY_CACHE_TTL: Duration = Duration.ofHours(1)
        const val MAX_CACHED_KEYS: Long = 100
        const val MAX_CACHED_DISCOVERY: Long = 10

        private val MIN_FETCH_INTERVAL_NANOS: Long = MIN_FETCH_INTERVAL.toNanos()

        fun configureRestClient(
            builder: RestClient.Builder,
            connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
            readTimeout: Duration = DEFAULT_READ_TIMEOUT
        ): RestClient.Builder {
            val httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .build()
            val requestFactory = JdkClientHttpRequestFactory(httpClient).apply {
                setReadTimeout(readTimeout)
            }
            return builder.requestFactory(requestFactory)
        }

        fun defaultRestClient(): RestClient =
            configureRestClient(RestClient.builder()).build()
    }
}
