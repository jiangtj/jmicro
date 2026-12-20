package com.jiangtj.micro.auth.servlet;

import com.jiangtj.micro.auth.annotations.Logic;
import com.jiangtj.micro.auth.context.AuthContext;
import com.jiangtj.micro.auth.context.Authorization;
import com.jiangtj.micro.auth.context.Subject;
import com.jiangtj.micro.auth.core.AuthProperties;
import com.jiangtj.micro.auth.exceptions.NoPermissionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DefaultAuthServiceTest {

    private DefaultAuthService authService;
    private AuthProperties properties;
    private AuthHolder authHolder;

    @BeforeEach
    void setUp() {
        properties = new AuthProperties();
        authHolder = mock(AuthHolder.class);
        authService = new DefaultAuthService();
        ReflectionTestUtils.setField(authService, "properties", properties);
        ReflectionTestUtils.setField(authService, "authHolder", authHolder);
    }

    @Test
    void simpleModeUsesExactMatch() {
        setPermissions("book.*");
        properties.setPermissionMatch(AuthProperties.MatchMode.Simple);

        assertDoesNotThrow(() -> authService.hasPermission(Logic.AND, "book.*"));
        assertThrows(NoPermissionException.class, () -> authService.hasPermission(Logic.AND, "book.read"));
    }

    @Test
    void antModeUsesDefaultSeparator() {
        setPermissions("a:*");
        properties.setPermissionMatch(AuthProperties.MatchMode.Ant);

        assertDoesNotThrow(() -> authService.hasPermission(Logic.AND, "a:a"));
        assertThrows(NoPermissionException.class, () -> authService.hasPermission(Logic.AND, "a:a:a"));
    }

    @Test
    void antModeUsesConfiguredSeparator() {
        setPermissions("book.*", "a.*");
        properties.setPermissionMatch(AuthProperties.MatchMode.Ant);
        properties.setPathSeparator(".");

        assertDoesNotThrow(() -> authService.hasPermission(Logic.AND, "book.read"));
        assertThrows(NoPermissionException.class, () -> authService.hasPermission(Logic.AND, "book:read"));
        assertDoesNotThrow(() -> authService.hasPermission(Logic.AND, "a.b"));
        assertThrows(NoPermissionException.class, () -> authService.hasPermission(Logic.AND, "a.b.c"));

        setPermissions("a:*");
        properties.setPathSeparator(":");
        assertDoesNotThrow(() -> authService.hasPermission(Logic.AND, "a:b"));
        assertThrows(NoPermissionException.class, () -> authService.hasPermission(Logic.AND, "a.b"));
    }

    private void setPermissions(String... permissions) {
        AuthContext ctx = AuthContext.create(new Subject(), Authorization.create(List.of(), List.of(permissions)));
        when(authHolder.getAuthContext()).thenReturn(ctx);
    }
}
