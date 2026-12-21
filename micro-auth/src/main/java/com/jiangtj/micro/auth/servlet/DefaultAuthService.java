package com.jiangtj.micro.auth.servlet;

import com.jiangtj.micro.auth.annotations.Logic;
import com.jiangtj.micro.auth.context.AuthContext;
import com.jiangtj.micro.auth.core.AuthProperties;
import com.jiangtj.micro.auth.core.AuthService;
import com.jiangtj.micro.auth.core.AuthUtils;
import jakarta.annotation.Resource;

public class DefaultAuthService implements AuthService {
    @Resource
    private AuthHolder authHolder;
    @Resource
    private AuthProperties properties;

    @Override
    public AuthContext getContext() {
        return authHolder.getAuthContext();
    }

    @Override
    public void hasPermission(Logic logic, String... permissions) {
        if (properties.getPermissionMatch() == AuthProperties.MatchMode.Simple) {
            AuthUtils.hasPermission(getContext(), logic, permissions);
        } else {
            AuthUtils.hasAntPermission(getContext(), properties.getPathSeparator(), logic, permissions);
        }
    }
}
