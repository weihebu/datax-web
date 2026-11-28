package com.wugui.datax.admin.tool.query;

import com.google.common.collect.Lists;
import com.wugui.datax.admin.entity.JobDatasource;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * for HBase2.X and Phoenix5.X (requires external phoenix JDBC driver in lib/ if used)
 */
public class Hbase20XsqlQueryTool extends BaseQueryTool implements QueryToolInterface {

    public Hbase20XsqlQueryTool(JobDatasource jobJdbcDatasource) throws SQLException {
        super(jobJdbcDatasource);
    }

    @Override
    public List<String> getTableNames(String tableSchema) {
        List<String> tables = new ArrayList<>();
        try (Connection conn = getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            try (ResultSet rs = metaData.getTables(conn.getCatalog(), tableSchema, "%", new String[]{"TABLE"})) {
                while (rs.next()) {
                    tables.add(rs.getString("TABLE_NAME"));
                }
            }
        } catch (SQLException e) {
            logger.error("[getTableNames Exception] --> the exception message is:{}", e.getMessage());
        }
        return tables;
    }

    @Override
    public List<String> getColumnNames(String tableName, String datasource) {
        List<String> columnNames = Lists.newArrayList();
        try (Connection conn = getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            try (ResultSet rs = metaData.getColumns(conn.getCatalog(), null, tableName, "%")) {
                while (rs.next()) {
                    columnNames.add(rs.getString("COLUMN_NAME"));
                }
            }
        } catch (SQLException e) {
            logger.error("[getColumnNames Exception] --> the exception message is:{}", e.getMessage());
        }
        return columnNames;
    }
}
