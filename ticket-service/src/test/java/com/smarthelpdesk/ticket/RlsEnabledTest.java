package com.smarthelpdesk.ticket;

import com.smarthelpdesk.testsupport.PostgresTestConfig;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Guard for ADR-018: every table in `public` must have Row Level Security enabled, otherwise it
 * would be readable through Supabase's REST API with the public anon key.
 * If this fails, the latest migration created a table without
 * {@code ALTER TABLE <name> ENABLE ROW LEVEL SECURITY;}.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfig.class)
class RlsEnabledTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void everyPublicTableHasRowLevelSecurityEnabled() {
        List<String> unprotected = jdbc.queryForList("""
                SELECT c.relname
                FROM pg_class c
                JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = 'public'
                  AND c.relkind IN ('r', 'p')        -- ordinary and partitioned tables
                  AND NOT c.relrowsecurity
                  AND c.relname <> 'flyway_schema_history'   -- Flyway's own table, see V5 (no tenant data)
                ORDER BY c.relname
                """, String.class);

        assertThat(unprotected)
                .as("public tables without ROW LEVEL SECURITY")
                .isEmpty();
    }

    @Test
    void theGuardActuallyDetectsATableWithoutRls() {
        // Proves the query above is not vacuously empty: an unprotected table must show up.
        jdbc.execute("CREATE TABLE rls_guard_probe (id int)");
        try {
            List<String> unprotected = jdbc.queryForList("""
                    SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                    WHERE n.nspname = 'public' AND c.relkind IN ('r', 'p') AND NOT c.relrowsecurity
                      AND c.relname <> 'flyway_schema_history'
                    """, String.class);
            assertThat(unprotected).containsExactly("rls_guard_probe");
        } finally {
            jdbc.execute("DROP TABLE rls_guard_probe");
        }
    }
}
