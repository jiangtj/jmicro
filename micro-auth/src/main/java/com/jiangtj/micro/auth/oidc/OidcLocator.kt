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
import org.springframework.util.AntPathMatcher
import org.springframework.web.client.RestClient
import org.springframework.web.client.body
import java.security.Key
import java.util.Date
import java.util.concurrent.TimeUnit

private val log = KotlinLogging.logger {}

const val ORDER: Int = 10000

@Order(ORDER)
class OidcLocator(
    private val oidcProvider: List<OidcClient>,
    val rest: RestClient = RestClient.create()
) : Locator<Key>, JwtClaimsValidator {

    data class OICF(
        val issuer: String? = null,
        val jwks_uri: String? = null
    )

    data class JwksSet(
        val keys: List<*>
    )

    private data class CachedKey(
        val key: Key,
        val oidc: OidcClient
    )

    private val cache: Cache<String, CachedKey> = Caffeine.newBuilder()
        .expireAfterAccess(10, TimeUnit.DAYS)
        .build()

    private val discoveryCache: Cache<String, OICF> = Caffeine.newBuilder()
        .maximumSize(100)
        .expireAfterWrite(1, TimeUnit.HOURS)
        .build()

    override fun locate(header: Header): Key? {
        val kid = header.getKid() ?: return null

        cache.getIfPresent(kid)?.let { return it.key }

        oidcProvider.forEach {
            if (match(it, kid)) {
                log.debug { "matched oidc configuration: $it" }
                val key = handle(it, kid)
                if (key != null) {
                    return key
                }
                log.debug { "no key for oidc kid: $kid" }
            }
        }
        log.debug { "no matched oidc for kid: $kid" }
        return null
    }

    /**
     * 校验令牌的 issuer / audience 与必填声明。
     * 在签名校验通过后由 `JwtConverter` 调用。
     */
    override fun validate(header: Header, claims: Claims) {
        val kid = header.getKid() ?: throw JwtException("missing kid")
        val oidc = cache.getIfPresent(kid)?.oidc
            ?: oidcProvider.firstOrNull { match(it, kid) }
            ?: throw JwtException("no matched oidc for kid: $kid")

        val expectedIssuer = resolveIssuer(oidc)
            ?: throw JwtException("no issuer configured for oidc kid: $kid")
        val issuer = claims.issuer
        if (issuer.isNullOrBlank() || issuer != expectedIssuer) {
            throw JwtException("issuer mismatch: expected '$expectedIssuer', got '$issuer'")
        }

        val expectedAudience = oidc.audience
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

    private fun resolveIssuer(oidc: OidcClient): String? {
        val configured = oidc.issuer?.takeIf { it.isNotBlank() }
        val discovered = oidc.openidConfiguration
            ?.let { loadDiscovery(it)?.issuer?.takeIf { issuer -> issuer.isNotBlank() } }
        if (configured != null && discovered != null && configured != discovered) {
            log.warn { "oidc issuer mismatch: configured '$configured', discovered '$discovered'" }
            throw JwtException("oidc issuer mismatch: configured '$configured', discovered '$discovered'")
        }
        return configured ?: discovered
    }

    private fun loadDiscovery(uri: String): OICF? {
        discoveryCache.getIfPresent(uri)?.let { return it }
        val oicf = rest.get().uri(uri)
            .retrieve()
            .body<OICF>()
        log.debug { "oidc configuration: $oicf" }
        if (oicf != null) {
            discoveryCache.put(uri, oicf)
        }
        return oicf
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

    fun handle(oidc: OidcClient, kid: String): Key? {
        var jwksUri = oidc.jwksUri

        val openidConfigUri = oidc.openidConfiguration
        if (jwksUri == null && openidConfigUri != null) {
            jwksUri = loadDiscovery(openidConfigUri)?.jwks_uri
        }

        if (jwksUri == null) {
            log.debug { "no jwks_uri for oidc: $oidc" }
            return null
        }

        rest.get().uri(jwksUri)
            .retrieve()
            .body<JwksSet>()
            ?.keys
            ?.forEach { key ->
                val parse = Jwks.parser().build().parse(JsonUtils.toJson(key))
                log.debug { "oidc key: $parse" }
                val fetchKid = parse["kid"] as String
                val fetchKey = parse.toKey()
                cache.put(fetchKid, CachedKey(fetchKey, oidc))
            }

        return cache.getIfPresent(kid)?.key
    }
}
