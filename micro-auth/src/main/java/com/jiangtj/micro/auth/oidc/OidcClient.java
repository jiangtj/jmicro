package com.jiangtj.micro.auth.oidc;

import org.jspecify.annotations.Nullable;
import org.springframework.core.Ordered;

public interface OidcClient extends Ordered {

    String getPattern();

    MatcherStyle getMatcherStyle();

    String getPathSeparator();

    @Nullable String getJwksUri();

    @Nullable String getOpenidConfiguration();

    /**
     * 期望的令牌签发者（iss）。令牌中的 iss 必须与此值一致；
     * 未配置时将使用 openid-configuration 中的 issuer。
     */
    @Nullable String getIssuer();

    /**
     * 期望的令牌受众（aud）。配置后要求令牌的 aud 声明包含该值。
     */
    @Nullable String getAudience();
}
