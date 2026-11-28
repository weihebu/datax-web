package com.wugui.datax.admin.service.impl;

import com.google.common.collect.Lists;
import com.wugui.datax.admin.entity.JobDatasource;
import com.wugui.datax.admin.service.DatasourceQueryService;
import com.wugui.datax.admin.service.JobDatasourceService;
import com.wugui.datax.admin.tool.query.BaseQueryTool;
import com.wugui.datax.admin.tool.query.DatasourcePoolManager;
import com.wugui.datax.admin.tool.query.MongoDBQueryTool;
import com.wugui.datax.admin.tool.query.QueryToolFactory;
import com.wugui.datax.admin.util.JdbcConstants;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.SQLException;
import java.util.List;

/**
 * datasource query
 *
 * @author zhouhongfa@gz-yibo.com
 * @ClassName JdbcDatasourceQueryServiceImpl
 * @Version 2.0
 * @since 2019/7/31 20:51
 */
@Service
public class DatasourceQueryServiceImpl implements DatasourceQueryService {

    @Autowired
    private JobDatasourceService jobDatasourceService;

    @Autowired
    private DatasourcePoolManager datasourcePoolManager;

    @Override
    public List<String> getDBs(Long id) throws IOException {
        JobDatasource datasource = jobDatasourceService.getById(id);
        if (datasource == null) {
            return Lists.newArrayList();
        }
        try {
            return datasourcePoolManager.getOrLoadMetadata(id, "dbs", "", () -> {
                try {
                    return new MongoDBQueryTool(datasource).getDBNames();
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    @Override
    public List<String> getTables(Long id, String tableSchema) throws IOException {
        JobDatasource datasource = jobDatasourceService.getById(id);
        if (datasource == null) {
            return Lists.newArrayList();
        }
        if (JdbcConstants.HBASE.equals(datasource.getDatasource())) {
            throw new UnsupportedOperationException("HBase native client has been removed in lightweight build; use RDBMS/ClickHouse/MongoDB datasources.");
        }
        String qualifier = StringUtils.defaultString(tableSchema);
        try {
            return datasourcePoolManager.getOrLoadMetadata(id, "tables", qualifier, () -> {
                if (JdbcConstants.MONGODB.equals(datasource.getDatasource())) {
                    try {
                        return new MongoDBQueryTool(datasource).getCollectionNames(datasource.getDatabaseName());
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
                BaseQueryTool qTool = QueryToolFactory.getByDbType(datasource);
                if (StringUtils.isBlank(tableSchema)) {
                    return qTool.getTableNames();
                } else {
                    return qTool.getTableNames(tableSchema);
                }
            });
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    @Override
    public List<String> getTableSchema(Long id) {
        JobDatasource datasource = jobDatasourceService.getById(id);
        if (datasource == null) {
            return Lists.newArrayList();
        }
        return datasourcePoolManager.getOrLoadMetadata(id, "schema", "", () -> {
            BaseQueryTool qTool = QueryToolFactory.getByDbType(datasource);
            return qTool.getTableSchema();
        });
    }

    @Override
    public List<String> getCollectionNames(long id, String dbName) throws IOException {
        JobDatasource datasource = jobDatasourceService.getById(id);
        if (datasource == null) {
            return Lists.newArrayList();
        }
        try {
            return datasourcePoolManager.getOrLoadMetadata(id, "collections", StringUtils.defaultString(dbName), () -> {
                try {
                    return new MongoDBQueryTool(datasource).getCollectionNames(dbName);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    @Override
    public List<String> getColumns(Long id, String tableName) throws IOException {
        JobDatasource datasource = jobDatasourceService.getById(id);
        if (datasource == null) {
            return Lists.newArrayList();
        }
        if (JdbcConstants.HBASE.equals(datasource.getDatasource())) {
            throw new UnsupportedOperationException("HBase native client has been removed in lightweight build; use RDBMS/ClickHouse/MongoDB datasources.");
        }
        try {
            return datasourcePoolManager.getOrLoadMetadata(id, "columns", StringUtils.defaultString(tableName), () -> {
                if (JdbcConstants.MONGODB.equals(datasource.getDatasource())) {
                    try {
                        return new MongoDBQueryTool(datasource).getColumns(tableName);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
                BaseQueryTool queryTool = QueryToolFactory.getByDbType(datasource);
                return queryTool.getColumnNames(tableName, datasource.getDatasource());
            });
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    @Override
    public List<String> getColumnsByQuerySql(Long datasourceId, String querySql) throws SQLException {
        JobDatasource jdbcDatasource = jobDatasourceService.getById(datasourceId);
        if (jdbcDatasource == null) {
            return Lists.newArrayList();
        }
        BaseQueryTool queryTool = QueryToolFactory.getByDbType(jdbcDatasource);
        return queryTool.getColumnsByQuerySql(querySql);
    }
}
