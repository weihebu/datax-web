package com.wugui.datax.admin.tool.query;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;
import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoCredential;
import com.mongodb.ServerAddress;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.wugui.datax.admin.entity.JobDatasource;
import com.wugui.datax.admin.util.AESUtil;
import com.wugui.datax.admin.util.JdbcUtils;
import com.zaxxer.hikari.HikariDataSource;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.UnknownHostException;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Centralized Caffeine-managed pool and metadata cache for external datasources.
 * Replaces legacy raw Connection caching in LocalCacheUtil, preventing HikariDataSource leaks
 * and eliminating redundant per-request validation/schema round-trips.
 */
@Component
public class DatasourcePoolManager implements InitializingBean, DisposableBean {

    private static final Logger logger = LoggerFactory.getLogger(DatasourcePoolManager.class);

    private static volatile DatasourcePoolManager instance;

    public static DatasourcePoolManager getInstance() {
        if (instance == null) {
            synchronized (DatasourcePoolManager.class) {
                if (instance == null) {
                    DatasourcePoolManager fallback = new DatasourcePoolManager();
                    fallback.initCaches();
                    instance = fallback;
                }
            }
        }
        return instance;
    }

    @Value("${datax.metadata.cache.enabled:true}")
    private boolean metadataCacheEnabled = true;

    @Value("${datax.metadata.cache.ttl-seconds:300}")
    private long metadataCacheTtlSeconds = 300;

    @Value("${datax.metadata.query-timeout-seconds:15}")
    private int queryTimeoutSeconds = 15;

    private Cache<String, PooledJdbcDatasource> jdbcPoolCache;
    private Cache<String, PooledMongoClient> mongoClientCache;
    private Cache<String, List<String>> metadataCache;

    public static final class PooledJdbcDatasource {
        private final String fingerprint;
        private final HikariDataSource dataSource;
        private volatile String cachedSchema;

        PooledJdbcDatasource(String fingerprint, HikariDataSource dataSource) {
            this.fingerprint = fingerprint;
            this.dataSource = dataSource;
        }

        public String getFingerprint() {
            return fingerprint;
        }

        public HikariDataSource getDataSource() {
            return dataSource;
        }

        public String getCachedSchema() {
            return cachedSchema;
        }

        public void setCachedSchema(String cachedSchema) {
            this.cachedSchema = cachedSchema;
        }
    }

    public static final class PooledMongoClient {
        private final String fingerprint;
        private final MongoClient client;

        PooledMongoClient(String fingerprint, MongoClient client) {
            this.fingerprint = fingerprint;
            this.client = client;
        }

        public String getFingerprint() {
            return fingerprint;
        }

        public MongoClient getClient() {
            return client;
        }
    }

    @Override
    public void afterPropertiesSet() {
        initCaches();
        instance = this;
    }

    private void initCaches() {
        this.jdbcPoolCache = Caffeine.newBuilder()
                .maximumSize(100)
                .expireAfterAccess(Duration.ofHours(2))
                .executor(Runnable::run)
                .removalListener((String key, PooledJdbcDatasource value, RemovalCause cause) -> {
                    if (value != null && value.getDataSource() != null && !value.getDataSource().isClosed()) {
                        try {
                            value.getDataSource().close();
                            logger.info("Closed evicted HikariDataSource pool key={}, cause={}", key, cause);
                        } catch (Exception e) {
                            logger.warn("Error closing HikariDataSource pool key={}", key, e);
                        }
                    }
                })
                .build();

        this.mongoClientCache = Caffeine.newBuilder()
                .maximumSize(50)
                .expireAfterAccess(Duration.ofHours(2))
                .executor(Runnable::run)
                .removalListener((String key, PooledMongoClient value, RemovalCause cause) -> {
                    if (value != null && value.getClient() != null) {
                        try {
                            value.getClient().close();
                            logger.info("Closed evicted MongoClient key={}, cause={}", key, cause);
                        } catch (Exception e) {
                            logger.warn("Error closing MongoClient key={}", key, e);
                        }
                    }
                })
                .build();

        rebuildMetadataCache();
    }

    public void rebuildMetadataCache() {
        long ttl = Math.max(1L, metadataCacheTtlSeconds);
        this.metadataCache = Caffeine.newBuilder()
                .maximumSize(5000)
                .expireAfterWrite(Duration.ofSeconds(ttl))
                .build();
    }

    @Override
    public void destroy() {
        if (jdbcPoolCache != null) {
            jdbcPoolCache.invalidateAll();
            jdbcPoolCache.cleanUp();
        }
        if (mongoClientCache != null) {
            mongoClientCache.invalidateAll();
            mongoClientCache.cleanUp();
        }
        if (metadataCache != null) {
            metadataCache.invalidateAll();
        }
    }

    public PooledJdbcDatasource getOrCreateJdbcPool(JobDatasource ds) throws SQLException {
        com.wugui.datax.admin.util.SecurityValidator.validateJdbcUrl(ds.getJdbcUrl());
        String key = buildPoolKey(ds);
        String userName = decryptIfPossible(ds.getJdbcUsername());
        String password = decryptIfPossible(ds.getJdbcPassword());
        String driverClass = JdbcUtils.normalizeDriverClassName(ds.getJdbcDriverClass());
        String fingerprint = buildFingerprint(ds.getJdbcUrl(), userName, password, driverClass);

        PooledJdbcDatasource existing = jdbcPoolCache.getIfPresent(key);
        if (existing != null && fingerprint.equals(existing.getFingerprint()) && !existing.getDataSource().isClosed()) {
            return existing;
        }
        if (existing != null) {
            jdbcPoolCache.invalidate(key);
            jdbcPoolCache.cleanUp();
        }

        synchronized (key.intern()) {
            existing = jdbcPoolCache.getIfPresent(key);
            if (existing != null && fingerprint.equals(existing.getFingerprint()) && !existing.getDataSource().isClosed()) {
                return existing;
            }
            HikariDataSource hikari = createHikariDataSource(key, ds.getJdbcUrl(), userName, password, driverClass, 4, 1, 8000);
            PooledJdbcDatasource created = new PooledJdbcDatasource(fingerprint, hikari);
            jdbcPoolCache.put(key, created);
            return created;
        }
    }

    /**
     * One-shot connection test that never leaks or pollutes cached connection pools.
     */
    public boolean testJdbcConnection(JobDatasource ds) {
        com.wugui.datax.admin.util.SecurityValidator.validateJdbcUrl(ds.getJdbcUrl());
        String userName = decryptIfPossible(ds.getJdbcUsername());
        String password = decryptIfPossible(ds.getJdbcPassword());
        String driverClass = JdbcUtils.normalizeDriverClassName(ds.getJdbcDriverClass());
        try (HikariDataSource tempDs = createHikariDataSource("test-" + System.nanoTime(),
                ds.getJdbcUrl(), userName, password, driverClass, 1, 0, 5000);
             Connection conn = tempDs.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            return metaData != null && StringUtils.isNotEmpty(metaData.getDatabaseProductName());
        } catch (Exception e) {
            logger.error("[dataSourceTest Exception] --> {}", e.getMessage());
            return false;
        }
    }

    public MongoClient getOrCreateMongoClient(JobDatasource ds) throws UnknownHostException {
        String key = buildPoolKey(ds);
        String userName = decryptIfPossible(ds.getJdbcUsername());
        String password = decryptIfPossible(ds.getJdbcPassword());
        String fingerprint = buildFingerprint(ds.getJdbcUrl(), userName, password, ds.getDatabaseName());

        PooledMongoClient existing = mongoClientCache.getIfPresent(key);
        if (existing != null && fingerprint.equals(existing.getFingerprint())) {
            return existing.getClient();
        }
        if (existing != null) {
            mongoClientCache.invalidate(key);
            mongoClientCache.cleanUp();
        }

        synchronized (key.intern()) {
            existing = mongoClientCache.getIfPresent(key);
            if (existing != null && fingerprint.equals(existing.getFingerprint())) {
                return existing.getClient();
            }
            MongoClient client = createMongoClient(ds.getJdbcUrl(), userName, password, ds.getDatabaseName());
            mongoClientCache.put(key, new PooledMongoClient(fingerprint, client));
            return client;
        }
    }

    public boolean testMongoConnection(JobDatasource ds) {
        String userName = decryptIfPossible(ds.getJdbcUsername());
        String password = decryptIfPossible(ds.getJdbcPassword());
        try (MongoClient client = createMongoClient(ds.getJdbcUrl(), userName, password, ds.getDatabaseName())) {
            if (StringUtils.isNotBlank(ds.getDatabaseName())) {
                client.getDatabase(ds.getDatabaseName()).listCollectionNames().first();
            } else {
                client.listDatabaseNames().first();
            }
            return true;
        } catch (Exception e) {
            logger.error("[mongo dataSourceTest Exception] --> {}", e.getMessage());
            return false;
        }
    }

    /**
     * Fetch metadata list from Caffeine cache when enabled; non-empty results are cached for TTL.
     */
    public List<String> getOrLoadMetadata(Long datasourceId, String operation, String qualifier, Supplier<List<String>> loader) {
        if (!metadataCacheEnabled || datasourceId == null || metadataCacheTtlSeconds <= 0) {
            return loader.get();
        }
        String cacheKey = buildMetadataKey(datasourceId, operation, qualifier);
        List<String> cached = metadataCache.getIfPresent(cacheKey);
        if (cached != null) {
            return new ArrayList<>(cached);
        }
        List<String> loaded = loader.get();
        if (loaded != null && !loaded.isEmpty()) {
            metadataCache.put(cacheKey, List.copyOf(loaded));
        }
        return loaded;
    }

    /**
     * Evict connection pool and all cached metadata for a single datasource (called on update/delete/manual refresh).
     */
    public void evictDatasource(Long datasourceId) {
        if (datasourceId == null) {
            return;
        }
        String poolKey = "id:" + datasourceId;
        if (jdbcPoolCache != null) {
            jdbcPoolCache.invalidate(poolKey);
            jdbcPoolCache.cleanUp();
        }
        if (mongoClientCache != null) {
            mongoClientCache.invalidate(poolKey);
            mongoClientCache.cleanUp();
        }
        evictMetadataByDatasource(datasourceId);
    }

    public void evictMetadataByDatasource(Long datasourceId) {
        if (metadataCache == null || datasourceId == null) {
            return;
        }
        String prefix = "ds:" + datasourceId + ":";
        metadataCache.asMap().keySet().removeIf(k -> k.startsWith(prefix));
    }

    public void evictAllMetadata() {
        if (metadataCache != null) {
            metadataCache.invalidateAll();
        }
    }

    public int getQueryTimeoutSeconds() {
        return Math.max(1, queryTimeoutSeconds);
    }

    public boolean isMetadataCacheEnabled() {
        return metadataCacheEnabled;
    }

    public void setMetadataCacheEnabled(boolean metadataCacheEnabled) {
        this.metadataCacheEnabled = metadataCacheEnabled;
    }

    public long getMetadataCacheTtlSeconds() {
        return metadataCacheTtlSeconds;
    }

    public void setMetadataCacheTtlSeconds(long metadataCacheTtlSeconds) {
        this.metadataCacheTtlSeconds = metadataCacheTtlSeconds;
        rebuildMetadataCache();
    }

    public void setQueryTimeoutSeconds(int queryTimeoutSeconds) {
        this.queryTimeoutSeconds = queryTimeoutSeconds;
    }

    // Visible for tests
    public PooledJdbcDatasource getCachedJdbcPool(Long datasourceId) {
        return jdbcPoolCache != null && datasourceId != null ? jdbcPoolCache.getIfPresent("id:" + datasourceId) : null;
    }

    private HikariDataSource createHikariDataSource(String poolKey, String jdbcUrl, String username, String password,
                                                    String driverClass, int maxPoolSize, int minIdle, long connTimeoutMs) {
        HikariDataSource ds = new HikariDataSource();
        ds.setPoolName("datax-ext-" + poolKey.replaceAll("[^A-Za-z0-9_-]", "_"));
        ds.setJdbcUrl(jdbcUrl);
        if (username != null) {
            ds.setUsername(username);
        }
        if (password != null) {
            ds.setPassword(password);
        }
        if (StringUtils.isNotBlank(driverClass)) {
            ds.setDriverClassName(driverClass);
        }
        ds.setMaximumPoolSize(maxPoolSize);
        ds.setMinimumIdle(minIdle);
        ds.setConnectionTimeout(connTimeoutMs);
        ds.setValidationTimeout(3000);
        ds.setIdleTimeout(TimeUnit.MINUTES.toMillis(10));
        ds.setMaxLifetime(TimeUnit.MINUTES.toMillis(30));
        return ds;
    }

    private MongoClient createMongoClient(String rawUrl, String userName, String password, String databaseName) throws UnknownHostException {
        MongoClientSettings.Builder settingsBuilder = MongoClientSettings.builder()
                .applyToClusterSettings(b -> b.serverSelectionTimeout(5, TimeUnit.SECONDS))
                .applyToSocketSettings(b -> b.connectTimeout(5, TimeUnit.SECONDS).readTimeout(getQueryTimeoutSeconds(), TimeUnit.SECONDS));

        if (StringUtils.isNotBlank(userName) || StringUtils.isNotBlank(password)) {
            MongoCredential credential = MongoCredential.createCredential(
                    userName != null ? userName : "",
                    StringUtils.isNotBlank(databaseName) ? databaseName : "admin",
                    password != null ? password.toCharArray() : new char[0]
            );
            settingsBuilder.credential(credential);
        }
        if (rawUrl != null && (rawUrl.startsWith("mongodb://") || rawUrl.startsWith("mongodb+srv://"))) {
            settingsBuilder.applyConnectionString(new ConnectionString(rawUrl));
        } else {
            List<ServerAddress> hosts = parseMongoServerAddress(rawUrl);
            settingsBuilder.applyToClusterSettings(b -> b.hosts(hosts));
        }
        return MongoClients.create(settingsBuilder.build());
    }

    private List<ServerAddress> parseMongoServerAddress(String rawAddress) throws UnknownHostException {
        List<ServerAddress> addressList = new ArrayList<>();
        if (StringUtils.isBlank(rawAddress)) {
            throw new UnknownHostException("Empty MongoDB address");
        }
        for (String address : rawAddress.split(",")) {
            String[] tempAddress = address.trim().split(":");
            try {
                addressList.add(new ServerAddress(tempAddress[0], Integer.parseInt(tempAddress[1])));
            } catch (Exception e) {
                throw new UnknownHostException("Invalid MongoDB address: " + address);
            }
        }
        return addressList;
    }

    private String buildPoolKey(JobDatasource ds) {
        if (ds.getId() != null) {
            return "id:" + ds.getId();
        }
        return "name:" + Objects.toString(ds.getDatasourceName(), String.valueOf(ds.getJdbcUrl()));
    }

    private String buildMetadataKey(Long datasourceId, String operation, String qualifier) {
        return "ds:" + datasourceId + ":" + operation + ":" + (qualifier == null ? "" : qualifier);
    }

    private String buildFingerprint(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            sb.append(part == null ? "<null>" : part).append('|');
        }
        return sb.toString();
    }

    public static String decryptIfPossible(String value) {
        if (StringUtils.isBlank(value)) {
            return value;
        }
        String decrypted = AESUtil.decrypt(value);
        return decrypted != null ? decrypted : value;
    }
}
