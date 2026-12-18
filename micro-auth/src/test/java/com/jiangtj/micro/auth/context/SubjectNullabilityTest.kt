package com.jiangtj.micro.auth.context

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * 验证 `Subject` 的可空性契约：可选资料字段允许为 null，且在 `@NullMarked` 包下 Kotlin 调用方可以显式传入 null。
 */
class SubjectNullabilityTest {

    @Test
    fun `builder accepts null for optional profile fields`() {
        val subject = Subject.builder()
            .id("user1")
            .name(null)
            .displayName(null)
            .avatar(null)
            .type(null)
            .issuer("https://auth.example.com")
            .build()

        assertEquals("user1", subject.id)
        assertEquals("https://auth.example.com", subject.issuer)
        assertNull(subject.name)
        assertNull(subject.displayName)
        assertNull(subject.avatar)
        assertNull(subject.type)
    }

    @Test
    fun `setters accept null for optional profile fields`() {
        val subject = Subject()
        subject.id = "user1"
        subject.issuer = "https://auth.example.com"
        subject.name = null
        subject.displayName = null
        subject.avatar = null
        subject.type = null

        assertNull(subject.getName())
        assertNull(subject.getDisplayName())
        assertNull(subject.getAvatar())
        assertNull(subject.getType())
    }

    @Test
    fun `of factory accepts null for optional profile fields`() {
        val subject = Subject.of("user1", null, null, null, null, "https://auth.example.com")

        assertEquals("user1", subject.id)
        assertNull(subject.name)
        assertNull(subject.displayName)
        assertNull(subject.avatar)
        assertNull(subject.type)
    }
}
