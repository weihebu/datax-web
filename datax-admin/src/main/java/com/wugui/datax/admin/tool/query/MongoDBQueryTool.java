package com.wugui.datax.admin.tool.query;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.MongoIterable;
import com.wugui.datax.admin.entity.JobDatasource;
import org.apache.commons.lang3.StringUtils;
import org.bson.Document;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * MongoDB metadata query tool backed by Caffeine-managed MongoClient pool.
 */
public class MongoDBQueryTool {

    private final MongoClient client;
    private MongoDatabase database;

    public MongoDBQueryTool(JobDatasource jobDatasource) throws IOException {
        this.client = DatasourcePoolManager.getInstance().getOrCreateMongoClient(jobDatasource);
        if (StringUtils.isNotBlank(jobDatasource.getDatabaseName())) {
            this.database = this.client.getDatabase(jobDatasource.getDatabaseName());
        }
    }

    /**
     * 获取DB名称列表
     */
    public List<String> getDBNames() {
        MongoIterable<String> dbs = client.listDatabaseNames();
        return dbs.into(new ArrayList<>());
    }

    /**
     * 测试是否连接成功
     */
    public boolean dataSourceTest(String dbName) {
        MongoDatabase targetDb = StringUtils.isNotBlank(dbName) ? client.getDatabase(dbName) : database;
        return targetDb != null && targetDb.listCollectionNames().iterator().hasNext();
    }

    /**
     * 获取Collection名称列表
     */
    public List<String> getCollectionNames(String dbName) {
        MongoDatabase targetDb = StringUtils.isNotBlank(dbName) ? client.getDatabase(dbName) : database;
        if (targetDb == null) {
            return new ArrayList<>();
        }
        return targetDb.listCollectionNames().into(new ArrayList<>());
    }

    /**
     * 通过CollectionName查询列
     */
    public List<String> getColumns(String collectionName) {
        if (database == null) {
            return new ArrayList<>();
        }
        MongoCollection<Document> collection = database.getCollection(collectionName);
        Document document = collection.find(new Document()).first();
        List<String> list = new ArrayList<>();
        if (null == document || document.isEmpty()) {
            return list;
        }
        document.forEach((k, v) -> {
            if (null != v) {
                String type = v.getClass().getSimpleName();
                list.add(k + ":" + type);
            }
        });
        return list;
    }
}
