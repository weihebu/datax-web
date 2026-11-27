package com.wugui.admin;

import com.wugui.datax.admin.DataXAdminApplication;
import com.wugui.datax.admin.core.api.R;
import com.wugui.datax.admin.core.util.JacksonUtil;
import com.wugui.datax.admin.entity.*;
import com.wugui.datax.admin.mapper.*;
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

import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest(classes = DataXAdminApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class DataXAdminUpgradeTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private FilterRegistrationBean<UrlHandlerFilter> trailingSlashUrlHandlerFilter;

    @Autowired
    private JobGroupMapper jobGroupMapper;

    @Autowired
    private JobInfoMapper jobInfoMapper;

    @Autowired
    private JobLogMapper jobLogMapper;

    @Autowired
    private JobLogGlueMapper jobLogGlueMapper;

    @Autowired
    private JobLogReportMapper jobLogReportMapper;

    @Autowired
    private JobRegistryMapper jobRegistryMapper;

    @Autowired
    private JobTemplateMapper jobTemplateMapper;

    @Autowired
    private JobUserMapper jobUserMapper;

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

        // 3. Valid Bearer JWT accesses protected controller & MyBatis-Plus 3.5 PostgreSQL pagination
        String token = JwtTokenUtils.createToken(1, "admin", "ROLE_ADMIN", false);
        mockMvc.perform(get("/api/jobJdbcDatasource")
                        .param("current", "1")
                        .param("size", "10")
                        .param("status", "1")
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

    @Test
    public void testPostgresqlCrudAndDialectAcrossAllMappers() throws Exception {
        String token = JwtTokenUtils.createToken(1, "admin", "ROLE_ADMIN", false);
        String authHeader = JwtTokenUtils.TOKEN_PREFIX + token;

        // 1. JobProject: POST two projects (IdType.AUTO + Integer id + BOOLEAN flag default TRUE), GET list & paging
        mockMvc.perform(post("/api/jobProject")
                        .header(JwtTokenUtils.TOKEN_HEADER, authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"pg-project\",\"description\":\"PostgreSQL project 1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").value(true));

        mockMvc.perform(post("/api/jobProject")
                        .header(JwtTokenUtils.TOKEN_HEADER, authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"pg-project-2\",\"description\":\"PostgreSQL project 2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").value(true));

        mockMvc.perform(get("/api/jobProject/list")
                        .header(JwtTokenUtils.TOKEN_HEADER, authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[0].name").value("pg-project"))
                .andExpect(jsonPath("$.data[0].flag").value(true))
                .andExpect(jsonPath("$.data[1].id").value(2));

        mockMvc.perform(get("/api/jobProject")
                        .param("pageNo", "1")
                        .param("pageSize", "10")
                        .param("searchVal", "pg-project")
                        .header(JwtTokenUtils.TOKEN_HEADER, authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(2));

        // 2. JobDatasource: POST insert (verifies non-readonly tx + AES encryption + BIGSERIAL key), GET & DELETE
        mockMvc.perform(post("/api/jobJdbcDatasource")
                        .header(JwtTokenUtils.TOKEN_HEADER, authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"datasourceName\":\"pg-ds\",\"datasource\":\"postgresql\",\"jdbcUsername\":\"postgres\",\"jdbcPassword\":\"secret\",\"jdbcUrl\":\"jdbc:postgresql://127.0.0.1:5432/demo\",\"jdbcDriverClass\":\"org.postgresql.Driver\",\"comments\":\"test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").value(true));

        MvcResult dsListRes = mockMvc.perform(get("/api/jobJdbcDatasource/all")
                        .header(JwtTokenUtils.TOKEN_HEADER, authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].datasourceName").value("pg-ds"))
                .andReturn();
        Assertions.assertTrue(dsListRes.getResponse().getContentAsString().contains("pg-ds"));

        // 3. JobGroupMapper: reserved keyword "order" in save, update, findAll, find, findByAddressType
        JobGroup group = new JobGroup();
        group.setAppName("pg-executor");
        group.setTitle("PG执行器");
        group.setOrder(2);
        group.setAddressType(0);
        group.setAddressList("127.0.0.1:9998");
        jobGroupMapper.save(group);
        Assertions.assertTrue(group.getId() > 1);
        group.setOrder(3);
        jobGroupMapper.update(group);
        Assertions.assertFalse(jobGroupMapper.findAll().isEmpty());
        Assertions.assertFalse(jobGroupMapper.find("pg-executor", null, null).isEmpty());
        Assertions.assertFalse(jobGroupMapper.findByAddressType(0).isEmpty());

        // 4. JobInfoMapper & JobTemplateMapper: save, update, LIMIT/OFFSET pageList, incrementIdUpdate (BIGINT)
        Date now = new Date();
        JobInfo jobInfo = new JobInfo();
        jobInfo.setJobGroup(1);
        jobInfo.setJobCron("0 0/5 * * * ?");
        jobInfo.setJobDesc("pg-sync-job");
        jobInfo.setAddTime(now);
        jobInfo.setUpdateTime(now);
        jobInfo.setUserId(1);
        jobInfo.setProjectId(1);
        jobInfo.setGlueType("BEAN");
        jobInfo.setExecutorHandler("executorJobHandler");
        jobInfo.setExecutorRouteStrategy("FIRST");
        jobInfo.setExecutorBlockStrategy("SERIAL_EXECUTION");
        jobInfo.setTriggerStatus(1);
        jobInfo.setTriggerNextTime(System.currentTimeMillis() + 60_000L);
        jobInfoMapper.save(jobInfo);
        Assertions.assertTrue(jobInfo.getId() > 0);
        jobInfoMapper.incrementIdUpdate(jobInfo.getId(), 10086L);
        JobInfo loadedJob = jobInfoMapper.loadById(jobInfo.getId());
        Assertions.assertEquals(10086L, loadedJob.getIncStartId());
        Assertions.assertEquals(1, jobInfoMapper.pageList(0, 10, 1, -1, "pg-sync", null, 0, null).size());
        Assertions.assertFalse(jobInfoMapper.scheduleJobQuery(System.currentTimeMillis() + 120_000L, 10).isEmpty());

        JobTemplate template = new JobTemplate();
        template.setJobGroup(1);
        template.setJobCron("0 0 * * * ?");
        template.setJobDesc("pg-template");
        template.setAddTime(now);
        template.setUpdateTime(now);
        template.setUserId(1);
        template.setProjectId(1);
        template.setGlueType("BEAN");
        jobTemplateMapper.save(template);
        Assertions.assertTrue(template.getId() > 0);
        Assertions.assertEquals(1, jobTemplateMapper.pageList(0, 10, 1, "pg-template", null, 1, null).size());
        Assertions.assertEquals(1, jobTemplateMapper.pageListCount(0, 10, 1, "pg-template", null, 1, null));

        // 5. JobLogMapper, JobLogGlueMapper & JobLogReportMapper: camelCase aliases, NOT (...), LIMIT/OFFSET
        JobLog log = new JobLog();
        log.setJobGroup(1);
        log.setJobId(jobInfo.getId());
        log.setJobDesc("pg-sync-job");
        log.setTriggerTime(now);
        log.setTriggerCode(500);
        log.setHandleCode(0);
        jobLogMapper.save(log);
        Assertions.assertTrue(log.getId() > 0);
        Assertions.assertEquals(1, jobLogMapper.pageList(0, 10, 1, jobInfo.getId(), null, null, 2).size());

        Map<String, Object> reportMap = jobLogMapper.findLogReport(new Date(now.getTime() - 60_000L), new Date(now.getTime() + 60_000L));
        Assertions.assertNotNull(reportMap);
        Assertions.assertTrue(reportMap.containsKey("triggerDayCount"));
        Assertions.assertEquals(1, Integer.parseInt(String.valueOf(reportMap.get("triggerDayCount"))));

        List<Long> failIds = jobLogMapper.findFailJobLogIds(10);
        Assertions.assertTrue(failIds.contains(log.getId()));
        Assertions.assertNotNull(jobLogMapper.findClearLogIds(1, jobInfo.getId(), null, 5, 10));

        JobLogGlue glue = new JobLogGlue();
        glue.setJobId(jobInfo.getId());
        glue.setGlueType("GLUE_SHELL");
        glue.setGlueSource("echo ok");
        glue.setGlueRemark("init-glue");
        glue.setAddTime(now);
        glue.setUpdateTime(now);
        jobLogGlueMapper.save(glue);
        Assertions.assertTrue(glue.getId() > 0);
        jobLogGlueMapper.removeOld(jobInfo.getId(), 5);

        JobLogReport report = new JobLogReport();
        report.setTriggerDay(now);
        report.setRunningCount(1);
        report.setSucCount(2);
        report.setFailCount(0);
        jobLogReportMapper.save(report);
        Assertions.assertTrue(report.getId() > 0);
        Assertions.assertNotNull(jobLogReportMapper.queryLogReportTotal());

        // 6. JobRegistryMapper & JobUserMapper: INTERVAL arithmetic & CAST(#{id} AS INTEGER)
        jobRegistryMapper.registrySave("EXECUTOR", "pg-exec", "127.0.0.1:9998", 10.5, 30.2, 0.5, now);
        Assertions.assertFalse(jobRegistryMapper.findAll(90, now).isEmpty());
        Assertions.assertNotNull(jobRegistryMapper.findDead(90, now));

        Assertions.assertEquals(1, jobUserMapper.pageList(0, 10, "admin").size());
        Assertions.assertNotNull(jobUserMapper.getUserById(1));
        Assertions.assertEquals(1, jobUserMapper.getUsersByIds(new String[]{"1"}).size());
        Assertions.assertEquals(Collections.singletonList("admin").size(), 1);
    }

    @Test
    public void testLogbackSpringConfigurationAndRollingPolicy() {
        ch.qos.logback.classic.LoggerContext context =
                (ch.qos.logback.classic.LoggerContext) org.slf4j.LoggerFactory.getILoggerFactory();
        Assertions.assertEquals("admin", context.getName());

        long errorStatuses = context.getStatusManager().getCopyOfStatusList().stream()
                .filter(s -> s.getLevel() == ch.qos.logback.core.status.Status.ERROR)
                .count();
        Assertions.assertEquals(0L, errorStatuses);

        ch.qos.logback.classic.Logger rootLogger =
                context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ch.qos.logback.core.rolling.RollingFileAppender<?> fileAppender =
                (ch.qos.logback.core.rolling.RollingFileAppender<?>) rootLogger.getAppender("file");
        Assertions.assertNotNull(fileAppender);
        Assertions.assertTrue(fileAppender.getFile().endsWith("/datax-admin-test-logs/datax-admin.log"),
                "Unexpected active log file: " + fileAppender.getFile());

        Assertions.assertInstanceOf(ch.qos.logback.core.rolling.SizeAndTimeBasedRollingPolicy.class,
                fileAppender.getRollingPolicy());
        ch.qos.logback.core.rolling.SizeAndTimeBasedRollingPolicy<?> rollingPolicy =
                (ch.qos.logback.core.rolling.SizeAndTimeBasedRollingPolicy<?>) fileAppender.getRollingPolicy();
        Assertions.assertTrue(rollingPolicy.getFileNamePattern().endsWith("/datax-admin.%d{yyyy-MM-dd}.%i.log.gz"),
                "Unexpected rolling pattern: " + rollingPolicy.getFileNamePattern());

        // Verify early /tmp/datax-admin.log race condition no longer happens
        Assertions.assertFalse(new java.io.File("/tmp/datax-admin.log").exists());
    }
}
