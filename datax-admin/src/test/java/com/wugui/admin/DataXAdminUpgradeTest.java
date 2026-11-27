package com.wugui.admin;

import com.wugui.datax.admin.DataXAdminApplication;
import com.wugui.datax.admin.core.api.R;
import com.wugui.datax.admin.core.util.JacksonUtil;
import com.wugui.datax.admin.util.JdbcUtils;
import com.wugui.datax.admin.util.JwtTokenUtils;
import jakarta.servlet.Filter;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.UrlHandlerFilter;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest(classes = DataXAdminApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class DataXAdminUpgradeTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private FilterRegistrationBean<UrlHandlerFilter> trailingSlashUrlHandlerFilter;

    private MockMvc mockMvc;

    @BeforeEach
    public void setUp() {
        Filter urlFilter = trailingSlashUrlHandlerFilter.getFilter();
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(urlFilter)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    public void testJwtTokenUtilsWithJjwt013() {
        String token = JwtTokenUtils.createToken(1, "admin", "ROLE_ADMIN", true);
        Assertions.assertNotNull(token);
        Assertions.assertFalse(JwtTokenUtils.isExpiration(token));
        Assertions.assertEquals("admin", JwtTokenUtils.getUsername(token));
        Assertions.assertEquals(1, JwtTokenUtils.getUserId(token));
        Assertions.assertEquals("ROLE_ADMIN", JwtTokenUtils.getUserRole(token));
    }

    @Test
    public void testDriverClassNormalization() {
        Assertions.assertEquals("com.mysql.cj.jdbc.Driver",
                JdbcUtils.normalizeDriverClassName("com.mysql.jdbc.Driver"));
        Assertions.assertEquals("com.clickhouse.jdbc.ClickHouseDriver",
                JdbcUtils.normalizeDriverClassName("ru.yandex.clickhouse.ClickHouseDriver"));
        Assertions.assertEquals("oracle.jdbc.OracleDriver",
                JdbcUtils.normalizeDriverClassName("oracle.jdbc.driver.OracleDriver"));
        Assertions.assertEquals("org.postgresql.Driver",
                JdbcUtils.normalizeDriverClassName("org.postgresql.Driver"));
    }

    @Test
    public void testUnifiedApiResponseRContract() {
        R<String> ok = R.ok("hello");
        Assertions.assertEquals(0L, ok.getCode());
        Assertions.assertTrue(ok.ok());
        Assertions.assertEquals("hello", ok.getData());

        String json = JacksonUtil.writeValueAsString(ok);
        Assertions.assertNotNull(json);
        Assertions.assertTrue(json.contains("\"code\":0"));
        Assertions.assertTrue(json.contains("\"data\":\"hello\""));

        R<Object> fail = R.failed("bad request");
        Assertions.assertEquals(-1L, fail.getCode());
        Assertions.assertEquals("bad request", fail.getMsg());
    }

    @Test
    public void testOpenApi3DocsAndSwaggerUiAccessibleWithoutAuth() throws Exception {
        MvcResult apiDocsResult = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();
        String openApiJson = apiDocsResult.getResponse().getContentAsString();
        Assertions.assertTrue(openApiJson.contains("DataX Web Api Docs"));
        Assertions.assertTrue(openApiJson.contains("/api/jobJdbcDatasource"));

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk());
    }

    @Test
    public void testSecurityProtectionAndJwtAuthenticationFlow() throws Exception {
        // 1. Unauthenticated request to protected endpoint must be rejected (403)
        mockMvc.perform(get("/api/user/list"))
                .andExpect(status().isForbidden());

        // 2. Public executor registry endpoint is permitted without token
        mockMvc.perform(post("/api/registry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registryGroup\":\"EXECUTOR\",\"registryKey\":\"datax-executor\",\"registryValue\":\"127.0.0.1:9999\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        // 3. Valid Bearer JWT accesses protected controller & MyBatis-Plus 3.5 pagination
        String token = JwtTokenUtils.createToken(1, "admin", "ROLE_ADMIN", false);
        mockMvc.perform(get("/api/jobJdbcDatasource")
                        .param("current", "1")
                        .param("size", "10")
                        .header(JwtTokenUtils.TOKEN_HEADER, JwtTokenUtils.TOKEN_PREFIX + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 4. Trailing-slash route (/api/job/add/) is handled cleanly via UrlHandlerFilter (not 404)
        mockMvc.perform(post("/api/job/add/")
                        .header(JwtTokenUtils.TOKEN_HEADER, JwtTokenUtils.TOKEN_PREFIX + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobGroup\":1,\"jobCron\":\"invalid\",\"jobDesc\":\"test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(500));
    }
}
