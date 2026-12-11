package com.zhixuan.studio;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FlywayMigrationTest {

    private static final String LOCATION = "classpath:db/migration";

    @Test
    void migratesFreshSchemaThroughV4WithConstraintsAndIndexes() throws Exception {
        DataSource dataSource = dataSource();
        String schema = schemaName();
        try {
            Flyway flyway = flyway(dataSource, schema, null);
            flyway.migrate();

            JdbcClient jdbc = JdbcClient.create(dataSource);
            List<String> tables = jdbc.sql("""
                            select table_name from information_schema.tables
                            where table_schema = :schema
                            """)
                    .param("schema", schema)
                    .query(String.class)
                    .list();
            assertThat(tables).contains(
                    "author_account", "workspace", "book", "chapter", "document", "document_revision",
                    "chapter_delete_preview", "recycle_entry", "outline_node", "idempotency_record",
                    "sync_change", "sync_operation_receipt", "sync_cursor", "sync_conflict",
                    "backup_job", "backup_package", "restore_job", "restore_switch_preview",
                    "flyway_schema_history");

            assertThat(columnCount(jdbc, schema, "chapter", "content_html")).isZero();
            assertThat(constraintCount(jdbc, schema, "document_current_revision_fk")).isEqualTo(1);
            assertThat(constraintCount(jdbc, schema, "document_workspace_id_book_id_fkey")).isEqualTo(1);
            assertThat(constraintCount(jdbc, schema, "outline_node_book_id_parent_id_fkey")).isEqualTo(1);
            assertThat(indexCount(jdbc, schema, "chapter_active_position_key")).isEqualTo(1);
            assertThat(indexCount(jdbc, schema, "sync_change_book_seq_idx")).isEqualTo(1);
        } finally {
            dropSchema(dataSource, schema);
        }
    }

    @Test
    void v2RefusesLegacyNonEmptyContentHtml() throws Exception {
        DataSource dataSource = dataSource();
        String schema = schemaName();
        try {
            flyway(dataSource, schema, MigrationVersion.fromVersion("1")).migrate();

            JdbcClient jdbc = JdbcClient.create(dataSource);
            UUID accountId = UUID.randomUUID();
            UUID workspaceId = UUID.randomUUID();
            UUID bookId = UUID.randomUUID();
            jdbc.sql("insert into " + schema + ".author_account (id, username, display_name, password_hash) "
                            + "values (:id, 'legacy-author', '作者', 'hash')")
                    .param("id", accountId)
                    .update();
            jdbc.sql("insert into " + schema + ".workspace (id, owner_id) values (:id, :ownerId)")
                    .param("id", workspaceId)
                    .param("ownerId", accountId)
                    .update();
            jdbc.sql("insert into " + schema + ".book (id, workspace_id, title, status) "
                            + "values (:id, :workspaceId, '旧书', 'active')")
                    .param("id", bookId)
                    .param("workspaceId", workspaceId)
                    .update();
            jdbc.sql("insert into " + schema + ".chapter (book_id, title, position, content_html) "
                            + "values (:bookId, '旧章节', 1, '<p>legacy</p>')")
                    .param("bookId", bookId)
                    .update();

            assertThatThrownBy(() -> flyway(dataSource, schema, null).migrate())
                    .isInstanceOf(FlywayException.class)
                    .hasStackTraceContaining("V2 cannot migrate non-empty chapter.content_html automatically");

            assertThat(columnCount(jdbc, schema, "chapter", "content_html")).isEqualTo(1);
        } finally {
            dropSchema(dataSource, schema);
        }
    }

    private static Flyway flyway(DataSource dataSource, String schema, MigrationVersion target) {
        var configuration = Flyway.configure()
                .dataSource(dataSource)
                .schemas(schema)
                .defaultSchema(schema)
                .locations(LOCATION);
        if (target != null) {
            configuration.target(target);
        }
        return configuration.load();
    }

    private static DataSource dataSource() {
        String url = envOrDefault("ZX_DB_URL", "jdbc:postgresql://127.0.0.1:5432/zhixuan_test");
        String user = envOrDefault("ZX_DB_USER", "zhixuan");
        String password = System.getenv("ZX_DB_PASSWORD");
        if (password == null) {
            throw new IllegalStateException("ZX_DB_PASSWORD is required for Flyway migration tests");
        }
        return new DriverManagerDataSource(url, user, password);
    }

    private static String schemaName() {
        return "flyway_fresh_" + UUID.randomUUID().toString().replace("-", "");
    }

    private static int columnCount(JdbcClient jdbc, String schema, String table, String column) {
        return jdbc.sql("""
                        select count(*) from information_schema.columns
                        where table_schema = :schema and table_name = :table and column_name = :column
                        """)
                .param("schema", schema)
                .param("table", table)
                .param("column", column)
                .query(Integer.class)
                .single();
    }

    private static int constraintCount(JdbcClient jdbc, String schema, String constraint) {
        return jdbc.sql("""
                        select count(*) from information_schema.table_constraints
                        where table_schema = :schema and constraint_name = :constraint
                        """)
                .param("schema", schema)
                .param("constraint", constraint)
                .query(Integer.class)
                .single();
    }

    private static int indexCount(JdbcClient jdbc, String schema, String index) {
        return jdbc.sql("""
                        select count(*) from pg_indexes
                        where schemaname = :schema and indexname = :index
                        """)
                .param("schema", schema)
                .param("index", index)
                .query(Integer.class)
                .single();
    }

    private static void dropSchema(DataSource dataSource, String schema) throws Exception {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("drop schema if exists " + schema + " cascade");
        }
    }

    private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
