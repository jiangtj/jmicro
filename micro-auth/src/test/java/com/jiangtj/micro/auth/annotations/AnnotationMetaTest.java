package com.jiangtj.micro.auth.annotations;

import com.jiangtj.micro.web.aop.AnnotationPointcut;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertTrue;

class AnnotationMetaTest {

    @Test
    void hasSubjectImpliesHasLogin() {
        assertTrue(HasSubject.class.isAnnotationPresent(HasLogin.class));
        assertTrue(HasRole.class.isAnnotationPresent(HasLogin.class));
        assertTrue(HasPermission.class.isAnnotationPresent(HasLogin.class));
    }

    @Test
    void hasLoginPointcutMatchesHasSubjectAnnotatedMethodAndClass() throws NoSuchMethodException {
        AnnotationPointcut<HasLogin> pointcut = new AnnotationPointcut<>(HasLogin.class);
        Method method = SubjectAnnotatedService.class.getMethod("method");
        assertTrue(pointcut.matches(method, SubjectAnnotatedService.class));
        Method any = SubjectAnnotatedClass.class.getMethod("any");
        assertTrue(pointcut.matches(any, SubjectAnnotatedClass.class));
    }

    static class SubjectAnnotatedService {
        @HasSubject(id = "user")
        public void method() {
        }
    }

    @HasSubject
    static class SubjectAnnotatedClass {
        public void any() {
        }
    }
}
