package com.jiangtj.micro.auth.context;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultAuthorizationTest {

    @Test
    void copiesInputListsDefensively() {
        List<String> roles = new ArrayList<>(List.of("admin"));
        List<String> permissions = new ArrayList<>(List.of("book:read"));

        Authorization authorization = Authorization.create(roles, permissions);
        roles.add("guest");
        permissions.add("book:write");

        assertEquals(List.of("admin"), authorization.roles());
        assertEquals(List.of("book:read"), authorization.permissions());
    }

    @Test
    void returnedListsAreImmutable() {
        Authorization authorization = Authorization.create(List.of("admin"), List.of("book:read"));

        assertThrows(UnsupportedOperationException.class, () -> authorization.roles().add("guest"));
        assertThrows(UnsupportedOperationException.class, () -> authorization.permissions().add("book:write"));
    }

    @Test
    void emptyAuthorizationIsImmutable() {
        Authorization empty = Authorization.empty();

        assertSame(DefaultAuthorization.EMPTY, empty);
        assertTrue(empty.roles().isEmpty());
        assertTrue(empty.permissions().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> empty.roles().add("admin"));
    }

    @Test
    void rejectsNullCollections() {
        assertThrows(NullPointerException.class, () -> new DefaultAuthorization((List<String>) null));
        assertThrows(NullPointerException.class, () -> new DefaultAuthorization(List.of("admin"), null));
        assertThrows(NullPointerException.class, () -> Authorization.create((List<String>) null, List.of()));
    }

    @Test
    void rejectsNullElements() {
        assertThrows(NullPointerException.class,
            () -> Authorization.create(Arrays.asList("admin", null), List.of()));
        assertThrows(NullPointerException.class,
            () -> Authorization.create(List.of("admin"), Arrays.asList("book:read", null)));
    }
}
