package com.wugui.datax.admin.tool.meta;

/**
 * Postgresql数据库 meta信息查询
 *
 * @author zhouhongfa@gz-yibo.com
 * @ClassName PostgresqlDatabaseMeta
 * @Version 1.0
 * @since 2019/8/2 11:02
 */
public class PostgresqlDatabaseMeta extends BaseDatabaseMeta implements DatabaseInterface {

    private volatile static PostgresqlDatabaseMeta single;

    public static PostgresqlDatabaseMeta getInstance() {
        if (single == null) {
            synchronized (PostgresqlDatabaseMeta.class) {
                if (single == null) {
                    single = new PostgresqlDatabaseMeta();
                }
            }
        }
        return single;
    }

    @Override
    public String getSQLQueryPrimaryKey() {
        return "SELECT a.attname FROM pg_index i " +
                "JOIN pg_attribute a ON a.attrelid = i.indrelid AND a.attnum = ANY(i.indkey) " +
                "JOIN pg_class c ON c.oid = i.indrelid " +
                "JOIN pg_namespace n ON n.oid = c.relnamespace " +
                "WHERE i.indisprimary AND n.nspname = ? AND c.relname = ?";
    }

    @Override
    public String getSQLQueryTables() {
        return "SELECT c.relname AS tabname FROM pg_class c " +
                "JOIN pg_namespace n ON n.oid = c.relnamespace " +
                "WHERE c.relkind IN ('r', 'p', 'v', 'm', 'f') " +
                "AND n.nspname NOT IN ('pg_catalog', 'information_schema') " +
                "AND n.nspname NOT LIKE 'pg_toast%' " +
                "AND c.relname NOT LIKE 'pg_%' AND c.relname NOT LIKE 'sql_%' " +
                "ORDER BY c.relname LIMIT 500";
    }


    @Override
    public String getSQLQueryTables(String... tableSchema) {
        String safeSchema = tableSchema != null && tableSchema.length > 0 && tableSchema[0] != null
                ? tableSchema[0].replace("'", "''")
                : "public";
        return "SELECT n.nspname || '.' || c.relname " +
                "FROM pg_class c " +
                "JOIN pg_namespace n ON n.oid = c.relnamespace " +
                "WHERE c.relkind IN ('r', 'p', 'v', 'm', 'f') " +
                "AND n.nspname = '" + safeSchema + "' " +
                "AND c.relname NOT LIKE 'pg_%' AND c.relname NOT LIKE 'sql_%' " +
                "ORDER BY c.relname";
    }

    @Override
    public String getSQLQueryTableSchema(String... args) {
        return "SELECT nspname FROM pg_namespace " +
                "WHERE nspname NOT LIKE 'pg_%' AND nspname <> 'information_schema' " +
                "ORDER BY nspname";
    }

    @Override
    public String getSQLQueryColumns(String... args) {
        return "SELECT a.attname AS name " +
                "FROM pg_attribute a " +
                "JOIN pg_class c ON a.attrelid = c.oid " +
                "JOIN pg_namespace n ON c.relnamespace = n.oid " +
                "WHERE n.nspname = ? AND c.relname = ? AND a.attnum > 0 AND NOT a.attisdropped " +
                "ORDER BY a.attnum";
    }

    @Override
    public String getSQLQueryComment(String schemaName, String tableName, String columnName) {
        return null;
    }
}
