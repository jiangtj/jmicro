package com.jiangtj.micro.auth.context;

import java.util.List;
import java.util.Objects;

/**
 * 默认的授权信息实现。
 *
 * 角色与权限列表在构造时做防御性拷贝并保持不可变，避免调用方后续修改原列表影响鉴权结果。
 */
public class DefaultAuthorization implements Authorization {

    private final List<String> roles;
    private final List<String> permissions;

    public static final Authorization EMPTY = new DefaultAuthorization();

    public DefaultAuthorization() {
        this(List.of());
    }

    public DefaultAuthorization(List<String> roles) {
        this(roles, List.of());
    }

    public DefaultAuthorization(List<String> roles, List<String> permissions) {
        this.roles = List.copyOf(Objects.requireNonNull(roles, "roles must not be null"));
        this.permissions = List.copyOf(Objects.requireNonNull(permissions, "permissions must not be null"));
    }

    @Override
    public List<String> roles() {
        return roles;
    }

    @Override
    public List<String> permissions() {
        return permissions;
    }
}
