package com.wugui.datax.admin.tool.query;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.Lists;
import com.wugui.datatx.core.util.Constants;
import com.wugui.datax.admin.entity.JobDatasource;
import com.wugui.datax.admin.tool.database.ColumnInfo;
import com.wugui.datax.admin.tool.database.DasColumn;
import com.wugui.datax.admin.tool.database.TableInfo;
import com.wugui.datax.admin.tool.meta.DatabaseInterface;
import com.wugui.datax.admin.tool.meta.DatabaseMetaFactory;
import com.wugui.datax.admin.util.JdbcConstants;
import com.wugui.datax.admin.util.JdbcUtils;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 抽象查询工具（基于 Caffeine 托管 HikariDataSource 连接池与系统目录快速查询）
 *
 * @author zhouhongfa@gz-yibo.com
 * @ClassName BaseQueryTool
 * @Version 2.0
 * @since 2019/7/18 9:22
 */
public abstract class BaseQueryTool implements QueryToolInterface {

    protected static final Logger logger = LoggerFactory.getLogger(BaseQueryTool.class);

    /**
     * 用于获取查询语句
     */
    private final DatabaseInterface sqlBuilder;

    private final DatasourcePoolManager.PooledJdbcDatasource pooledDatasource;

    private final String currentDatabase;

    private final String jdbcUsername;

    /**
     * 构造方法（零额外网络往返，直接绑定已缓存的 HikariDataSource 连接池）
     *
     * @param jobDatasource
     */
    BaseQueryTool(JobDatasource jobDatasource) throws SQLException {
        this.pooledDatasource = DatasourcePoolManager.getInstance().getOrCreateJdbcPool(jobDatasource);
        this.sqlBuilder = DatabaseMetaFactory.getByDbType(jobDatasource.getDatasource());
        this.currentDatabase = jobDatasource.getDatasource();
        this.jdbcUsername = DatasourcePoolManager.decryptIfPossible(jobDatasource.getJdbcUsername());
    }

    protected Connection getConnection() throws SQLException {
        return this.pooledDatasource.getDataSource().getConnection();
    }

    protected int getQueryTimeoutSeconds() {
        return DatasourcePoolManager.getInstance().getQueryTimeoutSeconds();
    }

    protected void applyQueryTimeout(Statement stmt) {
        try {
            stmt.setQueryTimeout(getQueryTimeoutSeconds());
        } catch (SQLException | AbstractMethodError | UnsupportedOperationException ignored) {
            // Some JDBC drivers (e.g. older OLAP drivers) may not support setQueryTimeout
        }
    }

    /**
     * Lazily resolve and cache schema/catalog once per datasource pool.
     */
    protected String getCurrentSchema(Connection conn) {
        String cached = pooledDatasource.getCachedSchema();
        if (StringUtils.isNotBlank(cached)) {
            return cached;
        }
        String res = null;
        if (JdbcConstants.POSTGRESQL.equals(currentDatabase)) {
            try {
                res = conn.getSchema();
            } catch (SQLException ignored) {
                // fallback below
            }
            if (StringUtils.isBlank(res)) {
                res = "public";
            }
        } else {
            try {
                res = conn.getCatalog();
            } catch (SQLException e) {
                try {
                    res = conn.getSchema();
                } catch (SQLException e1) {
                    logger.debug("[getSchema Exception] --> {}", e1.getMessage());
                }
            }
            if (StringUtils.isBlank(res)) {
                try {
                    res = conn.getSchema();
                } catch (SQLException ignored) {
                    // fallback below
                }
            }
            if (StringUtils.isBlank(res) && StringUtils.isNotBlank(jdbcUsername)) {
                res = jdbcUsername.toUpperCase();
            }
        }
        if (StringUtils.isNotBlank(res)) {
            pooledDatasource.setCachedSchema(res);
        }
        return res;
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public TableInfo buildTableInfo(String tableName) {
        //获取表信息
        List<Map<String, Object>> tableInfos = this.getTableInfo(tableName);
        if (tableInfos == null || tableInfos.isEmpty()) {
            throw new NullPointerException("查询出错! ");
        }

        TableInfo tableInfo = new TableInfo();
        //表名，注释
        List tValues = new ArrayList(tableInfos.get(0).values());

        tableInfo.setName(Objects.toString(tValues.get(0), ""));
        tableInfo.setComment(tValues.size() > 1 ? Objects.toString(tValues.get(1), "") : "");

        //获取所有字段
        List<ColumnInfo> fullColumn = getColumns(tableName);
        tableInfo.setColumns(fullColumn);

        //获取主键列
        List<String> primaryKeys = getPrimaryKeys(tableName);
        logger.debug("主键列为：{}", primaryKeys);

        //设置ifPrimaryKey标志
        Set<String> pkSet = new HashSet<>(primaryKeys);
        fullColumn.forEach(e -> e.setIfPrimaryKey(pkSet.contains(e.getName())));
        return tableInfo;
    }

    //无论怎么查，返回结果都应该只有表名和表注释，遍历map拿value值即可
    @Override
    public List<Map<String, Object>> getTableInfo(String tableName) {
        String sqlQueryTableNameComment = sqlBuilder.getSQLQueryTableNameComment();
        List<Map<String, Object>> res = null;
        try (Connection conn = getConnection()) {
            String schema = getCurrentSchema(conn);
            res = JdbcUtils.executeQuery(conn, sqlQueryTableNameComment, ImmutableList.of(schema, tableName));
        } catch (SQLException e) {
            logger.error("[getTableInfo Exception] --> {}", e.getMessage());
        }
        return res;
    }

    @Override
    public List<Map<String, Object>> getTables() {
        String sqlQueryTables = sqlBuilder.getSQLQueryTables();
        List<Map<String, Object>> res = null;
        try (Connection conn = getConnection()) {
            String schema = getCurrentSchema(conn);
            res = JdbcUtils.executeQuery(conn, sqlQueryTables, ImmutableList.of(schema));
        } catch (SQLException e) {
            logger.error("[getTables Exception] --> {}", e.getMessage());
        }
        return res;
    }

    @Override
    public List<ColumnInfo> getColumns(String tableName) {
        List<ColumnInfo> fullColumn = Lists.newArrayList();
        String querySql = sqlBuilder.getSQLQueryFields(tableName);
        try (Connection conn = getConnection();
             Statement statement = conn.createStatement()) {
            applyQueryTimeout(statement);
            try (ResultSet resultSet = statement.executeQuery(querySql)) {
                ResultSetMetaData metaData = resultSet.getMetaData();
                List<DasColumn> dasColumns = buildDasColumn(conn, tableName, metaData);
                fullColumn = buildFullColumn(dasColumns);
            }
        } catch (SQLException e) {
            logger.error("[getColumns Exception] --> {}", e.getMessage());
        }
        return fullColumn;
    }

    private List<ColumnInfo> buildFullColumn(List<DasColumn> dasColumns) {
        List<ColumnInfo> res = Lists.newArrayList();
        dasColumns.forEach(e -> {
            ColumnInfo columnInfo = new ColumnInfo();
            columnInfo.setName(e.getColumnName());
            columnInfo.setComment(e.getColumnComment());
            columnInfo.setType(e.getColumnTypeName());
            columnInfo.setIfPrimaryKey(e.isIsprimaryKey());
            columnInfo.setIsnull(e.getIsNull());
            res.add(columnInfo);
        });
        return res;
    }

    //构建DasColumn对象（批量拉取注释，消除 N+1 查询）
    private List<DasColumn> buildDasColumn(Connection conn, String tableName, ResultSetMetaData metaData) {
        List<DasColumn> res = Lists.newArrayList();
        try {
            int columnCount = metaData.getColumnCount();
            for (int i = 1; i <= columnCount; i++) {
                DasColumn dasColumn = new DasColumn();
                dasColumn.setColumnClassName(metaData.getColumnClassName(i));
                dasColumn.setColumnTypeName(metaData.getColumnTypeName(i));
                dasColumn.setColumnName(metaData.getColumnName(i));
                dasColumn.setIsNull(metaData.isNullable(i));
                res.add(dasColumn);
            }

            if (JdbcConstants.MYSQL.equals(currentDatabase) || JdbcConstants.ORACLE.equals(currentDatabase)) {
                String schema = getCurrentSchema(conn);
                String pureTable = extractPureTableName(tableName);
                Set<String> pkSet = new HashSet<>();
                DatabaseMetaData databaseMetaData = conn.getMetaData();
                try (ResultSet pkRs = databaseMetaData.getPrimaryKeys(null, null, pureTable)) {
                    while (pkRs.next()) {
                        pkSet.add(pkRs.getString("COLUMN_NAME"));
                    }
                }
                for (DasColumn col : res) {
                    col.setIsprimaryKey(pkSet.contains(col.getColumnName()));
                }

                Map<String, String> commentMap = loadTableColumnCommentsBatch(conn, schema, pureTable);
                for (DasColumn col : res) {
                    String comment = commentMap.get(col.getColumnName());
                    if (comment != null) {
                        col.setColumnComment(comment);
                    }
                }
            }
        } catch (SQLException e) {
            logger.error("[buildDasColumn Exception] --> {}", e.getMessage());
        }
        return res;
    }

    private Map<String, String> loadTableColumnCommentsBatch(Connection conn, String schema, String pureTable) {
        Map<String, String> comments = new HashMap<>();
        String sql;
        boolean hasSchemaParam;
        if (JdbcConstants.MYSQL.equals(currentDatabase)) {
            sql = "SELECT COLUMN_NAME, COLUMN_COMMENT FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ?";
            hasSchemaParam = true;
        } else if (JdbcConstants.ORACLE.equals(currentDatabase)) {
            sql = "SELECT column_name, comments FROM user_col_comments WHERE table_name = UPPER(?)";
            hasSchemaParam = false;
        } else {
            return comments;
        }
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            applyQueryTimeout(ps);
            if (hasSchemaParam) {
                ps.setString(1, schema);
                ps.setString(2, pureTable);
            } else {
                ps.setString(1, pureTable);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    comments.put(rs.getString(1), rs.getString(2));
                }
            }
        } catch (SQLException e) {
            logger.debug("[loadTableColumnCommentsBatch Exception] --> {}", e.getMessage());
        }
        return comments;
    }

    //获取指定表的主键，可能是多个，所以用list
    private List<String> getPrimaryKeys(String tableName) {
        List<String> res = Lists.newArrayList();
        String sqlQueryPrimaryKey = sqlBuilder.getSQLQueryPrimaryKey();
        if (StringUtils.isBlank(sqlQueryPrimaryKey)) {
            return res;
        }
        try (Connection conn = getConnection()) {
            String[] schemaAndTable = splitSchemaAndTable(conn, tableName);
            List<Map<String, Object>> pkColumns = JdbcUtils.executeQuery(conn, sqlQueryPrimaryKey,
                    ImmutableList.of(schemaAndTable[0], schemaAndTable[1]));
            pkColumns.forEach(e -> res.add((String) new ArrayList<>(e.values()).get(0)));
        } catch (SQLException e) {
            logger.error("[getPrimaryKeys Exception] --> {}", e.getMessage());
        }
        return res;
    }

    @Override
    public List<String> getColumnNames(String tableName, String datasource) {
        List<String> res = Lists.newArrayList();
        String safeTableName = com.wugui.datax.admin.util.SecurityValidator.validateExternalIdentifier(tableName, "表名");
        try (Connection conn = getConnection()) {
            // Fast path: direct system catalog query for PostgreSQL & MySQL (avoids SELECT * FROM partitioned/view WHERE 1=0)
            if (JdbcConstants.POSTGRESQL.equals(datasource) || JdbcConstants.MYSQL.equals(datasource)) {
                List<String> catalogCols = queryColumnsFromCatalog(conn, safeTableName, datasource);
                if (!catalogCols.isEmpty()) {
                    return catalogCols;
                }
            }

            String querySql = sqlBuilder.getSQLQueryFields(safeTableName);
            logger.debug("querySql: {}", querySql);
            try (Statement stmt = conn.createStatement()) {
                applyQueryTimeout(stmt);
                try (ResultSet rs = stmt.executeQuery(querySql)) {
                    ResultSetMetaData metaData = rs.getMetaData();
                    int columnCount = metaData.getColumnCount();
                    for (int i = 1; i <= columnCount; i++) {
                        String columnName = metaData.getColumnName(i);
                        if (JdbcConstants.HIVE.equals(datasource)) {
                            if (columnName.contains(Constants.SPLIT_POINT)) {
                                res.add(i - 1 + Constants.SPLIT_SCOLON + columnName.substring(columnName.indexOf(Constants.SPLIT_POINT) + 1) + Constants.SPLIT_SCOLON + metaData.getColumnTypeName(i));
                            } else {
                                res.add(i - 1 + Constants.SPLIT_SCOLON + columnName + Constants.SPLIT_SCOLON + metaData.getColumnTypeName(i));
                            }
                        } else {
                            res.add(columnName);
                        }
                    }
                }
            }
        } catch (SQLException e) {
            logger.error("[getColumnNames Exception] --> {}", e.getMessage());
        }
        return res;
    }

    private List<String> queryColumnsFromCatalog(Connection conn, String tableName, String datasource) {
        List<String> cols = new ArrayList<>();
        String sql;
        if (JdbcConstants.POSTGRESQL.equals(datasource)) {
            sql = sqlBuilder.getSQLQueryColumns();
        } else if (JdbcConstants.MYSQL.equals(datasource)) {
            sql = "SELECT column_name FROM information_schema.columns WHERE table_schema = ? AND table_name = ? ORDER BY ordinal_position";
        } else {
            return cols;
        }
        if (StringUtils.isBlank(sql)) {
            return cols;
        }
        String[] schemaAndTable = splitSchemaAndTable(conn, tableName);
        if (StringUtils.isBlank(schemaAndTable[0]) || StringUtils.isBlank(schemaAndTable[1])) {
            return cols;
        }
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            applyQueryTimeout(ps);
            ps.setString(1, schemaAndTable[0]);
            ps.setString(2, schemaAndTable[1]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    cols.add(rs.getString(1));
                }
            }
        } catch (SQLException e) {
            logger.debug("[queryColumnsFromCatalog fallback] table={}, reason={}", tableName, e.getMessage());
        }
        return cols;
    }

    private String[] splitSchemaAndTable(Connection conn, String tableName) {
        if (StringUtils.isBlank(tableName)) {
            return new String[]{"", ""};
        }
        String trimmed = tableName.trim();
        int dotIdx = trimmed.indexOf('.');
        if (dotIdx > 0 && dotIdx < trimmed.length() - 1) {
            String schema = stripIdentifierQuotes(trimmed.substring(0, dotIdx));
            String table = stripIdentifierQuotes(trimmed.substring(dotIdx + 1));
            return new String[]{schema, table};
        }
        return new String[]{StringUtils.defaultString(getCurrentSchema(conn)), stripIdentifierQuotes(trimmed)};
    }

    private String extractPureTableName(String tableName) {
        if (StringUtils.isBlank(tableName)) {
            return "";
        }
        String trimmed = tableName.trim();
        int dotIdx = trimmed.lastIndexOf('.');
        String pure = dotIdx >= 0 ? trimmed.substring(dotIdx + 1) : trimmed;
        return stripIdentifierQuotes(pure);
    }

    private String stripIdentifierQuotes(String ident) {
        if (ident == null) {
            return "";
        }
        return ident.trim().replace("`", "").replace("\"", "").replace("[", "").replace("]", "");
    }

    @Override
    public List<String> getTableNames(String tableSchema) {
        List<String> tables = new ArrayList<>();
        String safeSchema = com.wugui.datax.admin.util.SecurityValidator.validateExternalIdentifier(tableSchema, "Schema");
        String sql = getSQLQueryTables(safeSchema);
        if (StringUtils.isBlank(sql)) {
            return tables;
        }
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            applyQueryTimeout(stmt);
            try (ResultSet rs = stmt.executeQuery(sql)) {
                while (rs.next()) {
                    tables.add(rs.getString(1));
                }
            }
            tables.sort(Comparator.naturalOrder());
        } catch (SQLException e) {
            logger.error("[getTableNames Exception] --> {}", e.getMessage());
        }
        return tables;
    }

    @Override
    public List<String> getTableNames() {
        List<String> tables = new ArrayList<>();
        String sql = getSQLQueryTables();
        if (StringUtils.isBlank(sql)) {
            return tables;
        }
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            applyQueryTimeout(stmt);
            try (ResultSet rs = stmt.executeQuery(sql)) {
                while (rs.next()) {
                    tables.add(rs.getString(1));
                }
            }
        } catch (SQLException e) {
            logger.error("[getTableNames Exception] --> {}", e.getMessage());
        }
        return tables;
    }

    public Boolean dataSourceTest() {
        try (Connection conn = getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            if (metaData.getDatabaseProductName().length() > 0) {
                return true;
            }
        } catch (SQLException e) {
            logger.error("[dataSourceTest Exception] --> {}", e.getMessage());
        }
        return false;
    }

    protected String getSQLQueryTables(String tableSchema) {
        return sqlBuilder.getSQLQueryTables(tableSchema);
    }

    /**
     * 不需要其他参数的可不重写
     *
     * @return
     */
    protected String getSQLQueryTables() {
        return sqlBuilder.getSQLQueryTables();
    }

    @Override
    public List<String> getColumnsByQuerySql(String querySql) throws SQLException {
        List<String> res = Lists.newArrayList();
        String cleanedSql = com.wugui.datax.admin.util.SecurityValidator.validateReadOnlySelectSql(querySql);
        // Wrap as read-only zero-row subquery so GROUP BY / ORDER BY / LIMIT / existing WHERE all work safely
        String probeSql = "SELECT * FROM (" + cleanedSql + ") datax_meta_q WHERE 1=0";
        try (Connection conn = getConnection()) {
            Boolean previousReadOnly = null;
            try {
                previousReadOnly = conn.isReadOnly();
                conn.setReadOnly(true);
            } catch (SQLException ignored) {
                // Some JDBC drivers do not support toggling readOnly dynamically
            }
            try (Statement stmt = conn.createStatement()) {
                applyQueryTimeout(stmt);
                try (ResultSet rs = stmt.executeQuery(probeSql)) {
                    ResultSetMetaData metaData = rs.getMetaData();
                    int columnCount = metaData.getColumnCount();
                    for (int i = 1; i <= columnCount; i++) {
                        res.add(metaData.getColumnName(i));
                    }
                }
            } finally {
                if (previousReadOnly != null) {
                    try {
                        conn.setReadOnly(previousReadOnly);
                    } catch (SQLException ignored) {
                        // ignore reset error
                    }
                }
            }
        }
        return res;
    }

    @Override
    public long getMaxIdVal(String tableName, String primaryKey) {
        long maxVal = 0;
        String safeTable = com.wugui.datax.admin.util.SecurityValidator.validateExternalIdentifier(tableName, "表名");
        String safePk = com.wugui.datax.admin.util.SecurityValidator.validateExternalIdentifier(primaryKey, "主键字段");
        String sql = getSQLMaxID(safeTable, safePk);
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            applyQueryTimeout(stmt);
            try (ResultSet rs = stmt.executeQuery(sql)) {
                if (rs.next()) {
                    maxVal = rs.getLong(1);
                }
            }
        } catch (SQLException e) {
            logger.error("[getMaxIdVal Exception] --> {}", e.getMessage());
        }
        return maxVal;
    }

    private String getSQLMaxID(String tableName, String primaryKey) {
        return sqlBuilder.getMaxId(tableName, primaryKey);
    }

    public void executeCreateTableSql(String querySql) {
        if (StringUtils.isBlank(querySql)) {
            return;
        }
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            applyQueryTimeout(stmt);
            stmt.executeUpdate(querySql);
        } catch (SQLException e) {
            logger.error("[executeCreateTableSql Exception] --> {}", e.getMessage());
        }
    }

    public List<String> getTableSchema() {
        List<String> schemas = new ArrayList<>();
        String sql = getSQLQueryTableSchema();
        if (StringUtils.isBlank(sql)) {
            return schemas;
        }
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            applyQueryTimeout(stmt);
            try (ResultSet rs = stmt.executeQuery(sql)) {
                while (rs.next()) {
                    schemas.add(rs.getString(1));
                }
            }
        } catch (SQLException e) {
            logger.error("[getTableSchema Exception] --> {}", e.getMessage());
        }
        return schemas;
    }

    protected String getSQLQueryTableSchema() {
        return sqlBuilder.getSQLQueryTableSchema();
    }
}
