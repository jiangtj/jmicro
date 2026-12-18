package com.jiangtj.micro.auth.context;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

/**
 * AuthContextFactory 类用于创建 AuthContext 对象。
 */
public class AuthContextFactory {

    private final ObjectProvider<AuthContextConverter> converters;
    private final ObjectProvider<AuthContextHandler> handlers;
    @Nullable
    private volatile List<AuthContextConverter> convertersCache;
    @Nullable
    private volatile List<AuthContextHandler> handlersCache;

    public AuthContextFactory(ObjectProvider<AuthContextConverter> converters, ObjectProvider<AuthContextHandler> handlers) {
        this.converters = converters;
        this.handlers = handlers;
    }

    public AuthContext getAuthContext(AuthRequest request) {
        AuthContext ctx = convertRequest(request);
        if (ctx.isLogin()) {
            for (AuthContextHandler handler : getHandlers()) {
                handler.handle(ctx);
            }
        }
        return ctx;
    }

    private AuthContext convertRequest(AuthRequest request) {
        for (AuthContextConverter converter : getConverters()) {
            AuthContext context = converter.convert(request);
            if (context != null) {
                return context;
            }
        }
        return AuthContext.unLogin();
    }

    private List<AuthContextConverter> getConverters() {
        List<AuthContextConverter> cache = convertersCache;
        if (cache == null) {
            synchronized (this) {
                cache = convertersCache;
                if (cache == null) {
                    cache = converters.orderedStream().toList();
                    convertersCache = cache;
                }
            }
        }
        return cache;
    }

    private List<AuthContextHandler> getHandlers() {
        List<AuthContextHandler> cache = handlersCache;
        if (cache == null) {
            synchronized (this) {
                cache = handlersCache;
                if (cache == null) {
                    cache = handlers.orderedStream().toList();
                    handlersCache = cache;
                }
            }
        }
        return cache;
    }

}
