package com.jiangtj.micro.auth.oidc

import io.jsonwebtoken.Locator
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.web.client.RestClient
import java.security.Key

@AutoConfiguration
@EnableConfigurationProperties(JwtProperties::class)
class OpenIDConnectAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    fun openIDConnectJwtConverter(locators: List<Locator<out Key>>): JwtConverter {
        return JwtConverter(locators)
    }

    @Bean
    fun oidcLocator(
        jwtProperties: JwtProperties,
        oidcClients: ObjectProvider<OidcClient>,
        restClientBuilder: ObjectProvider<RestClient.Builder>,
    ): OidcLocator {
        val clients = oidcClients.orderedStream().toList()
        val oidc = clients.ifEmpty { jwtProperties.oidc }
        val builder = (restClientBuilder.getIfAvailable() ?: RestClient.builder()).clone()
        val rest = OidcLocator.configureRestClient(builder).build()
        return OidcLocator(oidc, rest)
    }

}
