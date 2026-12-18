package com.jiangtj.micro.auth.oidc

import io.jsonwebtoken.Claims
import io.jsonwebtoken.Header

/**
 * 已验签令牌的声明校验器。
 *
 * `JwtConverter` 在完成签名校验、构造 `JwtAuthContext` 之前调用命中 locator 的 `validate`，
 * 校验失败时应抛出异常（由 `JwtConverter` 统一转换为未登录上下文）。
 */
interface JwtClaimsValidator {
    fun validate(header: Header, claims: Claims)
}
