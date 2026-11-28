package com.wugui.admin;

import com.wugui.datax.admin.DataXAdminApplication;
import com.wugui.datax.admin.core.util.JacksonUtil;
import com.wugui.datax.admin.entity.JobDatasource;
import com.wugui.datax.admin.service.DatasourceQueryService;
import com.wugui.datax.admin.service.JobDatasourceService;
import com.wugui.datax.admin.tool.meta.OracleDatabaseMeta;
import com.wugui.datax.admin.tool.meta.PostgresqlDatabaseMeta;
import com.wugui.datax.admin.tool.query.DatasourcePoolManager;
import com.wugui.datax.admin.util.AESUtil;
import com.wugui.datax.admin.util.JSONUtils;
import com.wugui.datax.admin.util.JdbcConstants;
import com.wugui.datax.admin.util.JwtTokenUtils;
import com.wugui.datax.admin.util.PageUtils;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.UrlHandlerFilter;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest(classes = DataXAdminApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class MetadataAndJacksonUpgradeTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private FilterRegistrationBean<UrlHandlerFilter> trailingSlashUrlHandlerFilter;

    @Autowired
    private DatasourcePoolManager datasourcePoolManager;

    @Autowired
    private DatasourceQueryService datasourceQueryService;

    @Autowired
    private JobDatasourceService jobDatasourceService;

    private MockMvc mockMvc;
    private String adminAuthHeader;
    private Long createdDatasourceId;
    private String h2DbUrl;

    @BeforeEach
    public void setUp() {
        Filter urlFilter = trailingSlashUrlHandlerFilter.getFilter();
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(urlFilter)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        this.adminAuthHeader = JwtTokenUtils.TOKEN_PREFIX + JwtTokenUtils.createToken(1, "admin", "ROLE_ADMIN", true);
        this.datasourcePoolManager.setMetadataCacheEnabled(true);
        this.datasourcePoolManager.setMetadataCacheTtlSeconds(300);
        this.datasourcePoolManager.evictAllMetadata();
    }

    @AfterEach
    public void tearDown() {
        if (createdDatasourceId != null) {
            datasourcePoolManager.evictDatasource(createdDatasourceId);
            org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                    new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("admin", null, List.of()));
            try {
                jobDatasourceService.removeById(createdDatasourceId);
            } finally {
                org.springframework.security.core.context.SecurityContextHolder.clearContext();
            }
            createdDatasourceId = null;
        }
        datasourcePoolManager.setMetadataCacheEnabled(true);
        datasourcePoolManager.setMetadataCacheTtlSeconds(300);
        datasourcePoolManager.evictAllMetadata();
    }

    @Test
    public void testLegacyVulnerableDependenciesRemovedFromClasspath() {
        String[] removedClasses = {
                "com.alibaba.fastjson.JSON",
                "cn.hutool.core.util.StrUtil",
                "com.caucho.hessian.io.Hessian2Output",
                "io.jsonwebtoken.gson.io.GsonSerializer",
                "org.apache.hadoop.conf.Configuration",
                "org.apache.hadoop.hbase.client.ConnectionFactory"
        };
        for (String className : removedClasses) {
            Assertions.assertThrows(ClassNotFoundException.class,
                    () -> Class.forName(className),
                    "Expected removed dependency class to be absent from classpath: " + className);
        }
    }

    @Test
    public void testJsonUtilsChangeJsonEncryptAndDecryptWithJackson3() {
        String rawJobJson = """
                {
                  "job": {
                    "content": [
                      {
                        "reader": {
                          "name": "mysqlreader",
                          "parameter": {
                            "username": "src_user",
                            "password": "src_password_123"
                          }
                        },
                        "writer": {
                          "name": "postgresqlwriter",
                          "parameter": {
                            "username": "dst_user",
                            "password": "dst_password_456"
                          }
                        }
                      }
                    ]
                  }
                }
                """;

        String encrypted = JSONUtils.changeJson(rawJobJson, JSONUtils.encrypt);
        Assertions.assertNotNull(encrypted);
        Assertions.assertFalse(encrypted.contains("src_user"));
        Assertions.assertFalse(encrypted.contains("src_password_123"));
        Assertions.assertFalse(encrypted.contains("dst_user"));
        Assertions.assertFalse(encrypted.contains("dst_password_456"));
        Assertions.assertTrue(encrypted.contains("\"v2:"));

        String decrypted = JSONUtils.changeJson(encrypted, JSONUtils.decrypt);
        Assertions.assertNotNull(decrypted);
        Assertions.assertTrue(decrypted.contains("\"username\":\"src_user\""));
        Assertions.assertTrue(decrypted.contains("\"password\":\"src_password_123\""));
        Assertions.assertTrue(decrypted.contains("\"username\":\"dst_user\""));
        Assertions.assertTrue(decrypted.contains("\"password\":\"dst_password_456\""));

        // Reader/writer without credentials should pass through safely
        String noCredJson = "{\"job\":{\"content\":[{\"reader\":{\"parameter\":{}},\"writer\":{\"parameter\":{}}}]}}";
        Assertions.assertNotNull(JSONUtils.changeJson(noCredJson, JSONUtils.encrypt));
    }

    @Test
    public void testJackson3NonNullSerializationAndJobDatasourceDateFormat() {
        Map<String, Object> map = new HashMap<>();
        map.put("keep", "value");
        map.put("dropNull", null);
        String nonNullJson = JacksonUtil.writeValueAsStringNonNull(map);
        Assertions.assertEquals("{\"keep\":\"value\"}", nonNullJson);

        JobDatasource ds = new JobDatasource();
        ds.setDatasourceName("test-ds");
        ds.setCreateDate(new Date(1700000000000L));
        String dsJson = JacksonUtil.writeValueAsString(ds);
        Assertions.assertTrue(dsJson.contains("\"datasourceName\":\"test-ds\""));
        Assertions.assertTrue(dsJson.matches(".*\"createDate\":\"\\d{4}/\\d{2}/\\d{2}\".*"),
                "Expected formatted createDate in JSON: " + dsJson);
    }

    @Test
    public void testJwtTokenUtilsWithJackson3SerializerAndDeserializer() {
        String token = JwtTokenUtils.createToken(42, "jackson_admin", "ROLE_ADMIN", false);
        Assertions.assertNotNull(token);
        Assertions.assertFalse(JwtTokenUtils.isExpiration(token));
        Assertions.assertEquals(42, JwtTokenUtils.getUserId(token));
        Assertions.assertEquals("jackson_admin", JwtTokenUtils.getUsername(token));
        Assertions.assertEquals("ROLE_ADMIN", JwtTokenUtils.getUserRole(token));
    }

    @Test
    public void testPageUtilsReplacementsForHutool() {
        Assertions.assertEquals("create_date", PageUtils.toUnderlineCase("createDate"));
        Assertions.assertEquals("jdbc_driver_class", PageUtils.toUnderlineCase("jdbcDriverClass"));
        Assertions.assertEquals("user_id", PageUtils.toUnderlineCase("UserId"));
        Assertions.assertEquals("", PageUtils.toUnderlineCase(""));
        Assertions.assertNull(PageUtils.toUnderlineCase(null));

        Assertions.assertTrue(PageUtils.isLong("123456"));
        Assertions.assertTrue(PageUtils.isLong("-99"));
        Assertions.assertFalse(PageUtils.isLong("abc"));
        Assertions.assertFalse(PageUtils.isLong(""));
        Assertions.assertFalse(PageUtils.isLong(null));
    }

    @Test
    public void testOptimizedPostgresqlAndOracleCatalogSql() {
        PostgresqlDatabaseMeta pgMeta = PostgresqlDatabaseMeta.getInstance();
        String pgSchemaSql = pgMeta.getSQLQueryTableSchema();
        Assertions.assertTrue(pgSchemaSql.contains("pg_namespace"));
        Assertions.assertFalse(pgSchemaSql.contains("information_schema.tables"));

        String pgTablesSql = pgMeta.getSQLQueryTables("public");
        Assertions.assertTrue(pgTablesSql.contains("pg_class"));
        Assertions.assertTrue(pgTablesSql.contains("pg_namespace"));

        String pgColsSql = pgMeta.getSQLQueryColumns();
        Assertions.assertTrue(pgColsSql.contains("pg_attribute"));
        Assertions.assertTrue(pgColsSql.contains("pg_class"));

        String pgPkSql = pgMeta.getSQLQueryPrimaryKey();
        Assertions.assertTrue(pgPkSql.contains("pg_index"));

        OracleDatabaseMeta oraMeta = OracleDatabaseMeta.getInstance();
        Assertions.assertTrue(oraMeta.getSQLQueryTables().contains("user_tables"));
        Assertions.assertTrue(oraMeta.getSQLQueryTables("SCOTT").contains("all_tables"));
        Assertions.assertTrue(oraMeta.getSQLQueryTableSchema().contains("all_users"));
    }

    @Test
    public void testDatasourcePoolReuseMetadataCacheRefreshAndEviction() throws Exception {
        String dbName = "meta_speed_test_" + System.nanoTime();
        h2DbUrl = "jdbc:h2:mem:" + dbName + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";

        try (Connection conn = DriverManager.getConnection(h2DbUrl, "sa", "");
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE orders_demo (id BIGINT PRIMARY KEY, order_no VARCHAR(64), amount DECIMAL(10,2))");
            stmt.execute("CREATE TABLE users_demo (id BIGINT PRIMARY KEY, username VARCHAR(64))");
        }

        JobDatasource ds = new JobDatasource();
        ds.setDatasourceName("h2-meta-test");
        ds.setDatasource(JdbcConstants.MYSQL);
        ds.setJdbcUrl(h2DbUrl);
        ds.setJdbcUsername("sa");
        ds.setJdbcPassword("");
        ds.setJdbcDriverClass("org.h2.Driver");
        ds.setStatus(1);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("admin", null, List.of()));
        try {
            jobDatasourceService.save(ds);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        createdDatasourceId = ds.getId();
        Assertions.assertNotNull(createdDatasourceId);

        // 1. One-shot connection test should succeed without polluting cached pool map
        Assertions.assertTrue(datasourcePoolManager.testJdbcConnection(ds));
        Assertions.assertNull(datasourcePoolManager.getCachedJdbcPool(createdDatasourceId),
                "testJdbcConnection must not leave a pooled HikariDataSource behind");

        JobDatasource badDs = new JobDatasource();
        badDs.setJdbcUrl("jdbc:h2:tcp://127.0.0.1:1/nonexistent");
        badDs.setJdbcDriverClass("org.h2.Driver");
        Assertions.assertFalse(datasourcePoolManager.testJdbcConnection(badDs));

        // 2. Query tables and columns via MetadataController -> creates and reuses one HikariDataSource pool
        mockMvc.perform(get("/api/metadata/getTables")
                        .param("datasourceId", String.valueOf(createdDatasourceId))
                        .header(JwtTokenUtils.TOKEN_HEADER, adminAuthHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        DatasourcePoolManager.PooledJdbcDatasource firstPool = datasourcePoolManager.getCachedJdbcPool(createdDatasourceId);
        Assertions.assertNotNull(firstPool);
        HikariDataSource hikari1 = firstPool.getDataSource();
        Assertions.assertFalse(hikari1.isClosed());

        List<String> initialTables = datasourceQueryService.getTables(createdDatasourceId, null);
        Assertions.assertTrue(initialTables.contains("orders_demo"), "Expected orders_demo in " + initialTables);
        Assertions.assertTrue(initialTables.contains("users_demo"), "Expected users_demo in " + initialTables);

        List<String> columns = datasourceQueryService.getColumns(createdDatasourceId, "orders_demo");
        Assertions.assertTrue(columns.contains("id"), "Expected id in " + columns);
        Assertions.assertTrue(columns.contains("order_no"), "Expected order_no in " + columns);
        Assertions.assertTrue(columns.contains("amount"), "Expected amount in " + columns);

        // Pool instance must be reused across metadata queries
        DatasourcePoolManager.PooledJdbcDatasource secondPool = datasourcePoolManager.getCachedJdbcPool(createdDatasourceId);
        Assertions.assertSame(hikari1, secondPool.getDataSource(), "HikariDataSource pool should be reused");

        // 3. Verify 5-minute Caffeine metadata cache hits until manual POST /api/metadata/refresh
        try (Connection conn = DriverManager.getConnection(h2DbUrl, "sa", "");
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE late_added_table (id INT PRIMARY KEY)");
        }

        List<String> cachedTables = datasourceQueryService.getTables(createdDatasourceId, null);
        Assertions.assertFalse(cachedTables.contains("late_added_table"),
                "Cached metadata should be served before manual refresh");

        mockMvc.perform(post("/api/metadata/refresh")
                        .param("datasourceId", String.valueOf(createdDatasourceId))
                        .header(JwtTokenUtils.TOKEN_HEADER, adminAuthHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").value(true));

        List<String> refreshedTables = datasourceQueryService.getTables(createdDatasourceId, null);
        Assertions.assertTrue(refreshedTables.contains("late_added_table"),
                "Manual refresh should evict metadata cache and reveal late_added_table");

        // 4. Updating datasource via controller must evict & close old HikariDataSource pool
        JobDatasource updateReq = new JobDatasource();
        updateReq.setId(createdDatasourceId);
        updateReq.setDatasourceName("h2-meta-test-updated");
        updateReq.setDatasource(JdbcConstants.MYSQL);
        updateReq.setJdbcUrl(h2DbUrl);
        updateReq.setJdbcDriverClass("org.h2.Driver");

        mockMvc.perform(put("/api/jobJdbcDatasource")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JacksonUtil.writeValueAsString(updateReq))
                        .header(JwtTokenUtils.TOKEN_HEADER, adminAuthHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        Assertions.assertNull(datasourcePoolManager.getCachedJdbcPool(createdDatasourceId));
        Assertions.assertTrue(hikari1.isClosed(), "Old HikariDataSource must be closed after datasource update");

        // Re-populate pool, then delete via controller and assert pool closes again
        List<String> tablesAfterUpdate = datasourceQueryService.getTables(createdDatasourceId, null);
        Assertions.assertTrue(tablesAfterUpdate.contains("late_added_table"));
        HikariDataSource hikari2 = datasourcePoolManager.getCachedJdbcPool(createdDatasourceId).getDataSource();
        Assertions.assertNotSame(hikari1, hikari2);
        Assertions.assertFalse(hikari2.isClosed());

        mockMvc.perform(delete("/api/jobJdbcDatasource")
                        .param("idList", String.valueOf(createdDatasourceId))
                        .header(JwtTokenUtils.TOKEN_HEADER, adminAuthHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        Assertions.assertNull(datasourcePoolManager.getCachedJdbcPool(createdDatasourceId));
        Assertions.assertTrue(hikari2.isClosed(), "HikariDataSource must be closed after datasource deletion");
        createdDatasourceId = null;
    }
}
