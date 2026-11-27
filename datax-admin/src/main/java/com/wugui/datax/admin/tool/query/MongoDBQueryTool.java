package com.wugui.datax.admin.tool.query;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoCredential;
import com.mongodb.ServerAddress;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.MongoIterable;
import com.wugui.datax.admin.core.util.LocalCacheUtil;
import com.wugui.datax.admin.entity.JobDatasource;
import com.wugui.datax.admin.util.AESUtil;
import org.apache.commons.lang3.StringUtils;
import org.bson.Document;

import java.io.IOException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MongoDBQueryTool {

    private static MongoClient connection = null;
    private static MongoDatabase collections;

    public MongoDBQueryTool(JobDatasource jobDatasource) throws IOException {
        if (LocalCacheUtil.get(jobDatasource.getDatasourceName()) == null) {
            getDataSource(jobDatasource);
        } else {
            connection = (MongoClient) LocalCacheUtil.get(jobDatasource.getDatasourceName());
            if (connection == null) {
                LocalCacheUtil.remove(jobDatasource.getDatasourceName());
                getDataSource(jobDatasource);
            }
        }
        LocalCacheUtil.set(jobDatasource.getDatasourceName(), connection, 4 * 60 * 60 * 1000);
    }

    private void getDataSource(JobDatasource jobDatasource) throws IOException {
        String rawUrl = jobDatasource.getJdbcUrl();
        String userName = decryptIfPossible(jobDatasource.getJdbcUsername());
        String password = decryptIfPossible(jobDatasource.getJdbcPassword());

        if (StringUtils.isBlank(userName) && StringUtils.isBlank(password)) {
            if (rawUrl != null && (rawUrl.startsWith("mongodb://") || rawUrl.startsWith("mongodb+srv://"))) {
                connection = MongoClients.create(new ConnectionString(rawUrl));
            } else {
                List<ServerAddress> hosts = parseServerAddress(rawUrl);
                MongoClientSettings settings = MongoClientSettings.builder()
                        .applyToClusterSettings(builder -> builder.hosts(hosts))
                        .build();
                connection = MongoClients.create(settings);
            }
        } else {
            MongoCredential credential = MongoCredential.createCredential(
                    userName,
                    jobDatasource.getDatabaseName(),
                    password != null ? password.toCharArray() : new char[0]
            );
            MongoClientSettings.Builder settingsBuilder = MongoClientSettings.builder()
                    .credential(credential);
            if (rawUrl != null && (rawUrl.startsWith("mongodb://") || rawUrl.startsWith("mongodb+srv://"))) {
                settingsBuilder.applyConnectionString(new ConnectionString(rawUrl));
            } else {
                List<ServerAddress> hosts = parseServerAddress(rawUrl);
                settingsBuilder.applyToClusterSettings(builder -> builder.hosts(hosts));
            }
            connection = MongoClients.create(settingsBuilder.build());
        }
        if (StringUtils.isNotBlank(jobDatasource.getDatabaseName())) {
            collections = connection.getDatabase(jobDatasource.getDatabaseName());
        }
    }

    private static String decryptIfPossible(String value) {
        if (StringUtils.isBlank(value)) {
            return value;
        }
        String decrypted = AESUtil.decrypt(value);
        return decrypted != null ? decrypted : value;
    }

    // 关闭连接
    public static void sourceClose() {
        if (connection != null) {
            connection.close();
        }
    }

    /**
     * 获取DB名称列表
     *
     * @return
     */
    public List<String> getDBNames() {
        MongoIterable<String> dbs = connection.listDatabaseNames();
        return dbs.into(new ArrayList<>());
    }

    /**
     * 测试是否连接成功
     *
     * @return
     */
    public boolean dataSourceTest(String dbName) {
        collections = connection.getDatabase(dbName);
        return collections.listCollectionNames().iterator().hasNext();
    }

    /**
     * 获取Collection名称列表
     *
     * @return
     */
    public List<String> getCollectionNames(String dbName) {
        collections = connection.getDatabase(dbName);
        return collections.listCollectionNames().into(new ArrayList<>());
    }

    /**
     * 通过CollectionName查询列
     *
     * @param collectionName
     * @return
     */
    public List<String> getColumns(String collectionName) {
        MongoCollection<Document> collection = collections.getCollection(collectionName);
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

    /**
     * 判断地址类型是否符合要求
     *
     * @param addressList
     * @return
     */
    private static boolean isHostPortPattern(List<Object> addressList) {
        for (Object address : addressList) {
            String regex = "(\\S+):([0-9]+)";
            if (!((String) address).matches(regex)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 转换为mongo地址协议
     *
     * @param rawAddress
     * @return
     */
    private static List<ServerAddress> parseServerAddress(String rawAddress) throws UnknownHostException {
        List<ServerAddress> addressList = new ArrayList<>();
        for (String address : Arrays.asList(rawAddress.split(","))) {
            String[] tempAddress = address.split(":");
            try {
                ServerAddress sa = new ServerAddress(tempAddress[0], Integer.parseInt(tempAddress[1]));
                addressList.add(sa);
            } catch (Exception e) {
                throw new UnknownHostException();
            }
        }
        return addressList;
    }
}
