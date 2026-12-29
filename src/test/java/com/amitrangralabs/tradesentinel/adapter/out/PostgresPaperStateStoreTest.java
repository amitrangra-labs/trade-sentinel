package com.amitrangralabs.tradesentinel.adapter.out;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Covers the one piece of logic that must be right before any database exists: turning the connection
 * string Render provides into a JDBC URL plus credentials. The database round-trip itself is exercised
 * on deploy (and shares serialization with the file store, which {@link JsonPaperStateStoreTest} covers).
 */
class PostgresPaperStateStoreTest {

    @Test
    void parsesRenderStylePlatformUrlWithPort() {
        var store = PostgresPaperStateStore.fromDatabaseUrl("postgresql://bob:secret@db.example.com:5432/trades", "default");
        assertEquals("jdbc:postgresql://db.example.com:5432/trades", store.jdbcUrl());
        assertEquals("bob", store.user());
        assertEquals("secret", store.password());
    }

    @Test
    void defaultsPortWhenMissing() {
        // Render's internal connection string has no explicit port.
        var store = PostgresPaperStateStore.fromDatabaseUrl("postgresql://u:p@dpg-abc123/tradesentinel", "default");
        assertEquals("jdbc:postgresql://dpg-abc123:5432/tradesentinel", store.jdbcUrl());
        assertEquals("u", store.user());
        assertEquals("p", store.password());
    }

    @Test
    void urlDecodesCredentials() {
        var store = PostgresPaperStateStore.fromDatabaseUrl("postgresql://user:p%40ss%3Aword@host/db", "default");
        assertEquals("user", store.user());
        assertEquals("p@ss:word", store.password());
    }

    @Test
    void passesThroughAJdbcUrlUnchanged() {
        var store = PostgresPaperStateStore.fromDatabaseUrl("jdbc:postgresql://host:5432/db", "default");
        assertEquals("jdbc:postgresql://host:5432/db", store.jdbcUrl());
        assertNull(store.user());
        assertNull(store.password());
    }

    @Test
    void rejectsBlankUrl() {
        assertThrows(IllegalArgumentException.class, () -> PostgresPaperStateStore.fromDatabaseUrl("  ", "default"));
    }
}
