package com.jiangtj.micro.auth.context;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.core.Ordered;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthContextFactoryHandlerTest {

    @Test
    void handlersAreSkippedForUnLoginContext() {
        List<String> calls = new ArrayList<>();
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        // 模拟请求不匹配任何账号体系
        beanFactory.registerSingleton("noMatchConverter", (AuthContextConverter) request -> null);
        // handler 访问 subject() 会在未登录上下文上抛 401
        beanFactory.registerSingleton("subjectHandler", (AuthContextHandler) ctx -> {
            calls.add(ctx.subject().getId());
        });

        AuthContextFactory factory = new AuthContextFactory(
            beanFactory.getBeanProvider(AuthContextConverter.class),
            beanFactory.getBeanProvider(AuthContextHandler.class));

        AuthContext context = factory.getAuthContext(null);
        assertFalse(context.isLogin());
        assertSame(AuthContext.unLogin(), context);
        assertTrue(calls.isEmpty());
    }

    @Test
    void handlersAreSkippedWhenConverterReturnsUnLogin() {
        List<String> calls = new ArrayList<>();
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerSingleton("unLoginConverter", (AuthContextConverter) request -> AuthContext.unLogin());
        beanFactory.registerSingleton("handler", (AuthContextHandler) ctx -> calls.add("handled"));

        AuthContextFactory factory = new AuthContextFactory(
            beanFactory.getBeanProvider(AuthContextConverter.class),
            beanFactory.getBeanProvider(AuthContextHandler.class));

        AuthContext context = factory.getAuthContext(null);
        assertFalse(context.isLogin());
        assertTrue(calls.isEmpty());
    }

    @Test
    void handlersRunInOrderForLoginContext() {
        List<String> calls = new ArrayList<>();
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerSingleton("converter", (AuthContextConverter) request -> AuthContext.create("test"));
        beanFactory.registerSingleton("secondHandler", new OrderedHandler(2, calls));
        beanFactory.registerSingleton("firstHandler", new OrderedHandler(1, calls));

        AuthContextFactory factory = new AuthContextFactory(
            beanFactory.getBeanProvider(AuthContextConverter.class),
            beanFactory.getBeanProvider(AuthContextHandler.class));

        AuthContext context = factory.getAuthContext(null);
        assertTrue(context.isLogin());
        assertEquals("test", context.subject().getId());
        assertEquals(List.of("first", "second"), calls);
    }

    private record OrderedHandler(int order, List<String> calls) implements AuthContextHandler, Ordered {

        @Override
        public void handle(AuthContext ctx) {
            ctx.subject().setName(String.valueOf(order));
            calls.add(order == 1 ? "first" : "second");
        }

        @Override
        public int getOrder() {
            return order;
        }
    }
}
