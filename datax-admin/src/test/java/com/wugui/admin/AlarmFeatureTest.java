package com.wugui.admin;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.wugui.datatx.core.biz.model.ReturnT;
import com.wugui.datatx.core.enums.RegistryConfig;
import com.wugui.datatx.core.handler.IJobHandler;
import com.wugui.datax.admin.DataXAdminApplication;
import com.wugui.datax.admin.core.alarm.AlarmProperties;
import com.wugui.datax.admin.core.alarm.AlarmTypeEnum;
import com.wugui.datax.admin.core.alarm.JobAlarmer;
import com.wugui.datax.admin.core.alarm.impl.DingTalkJobAlarm;
import com.wugui.datax.admin.core.alarm.impl.EmailJobAlarm;
import com.wugui.datax.admin.core.thread.JobCompleteHelper;
import com.wugui.datax.admin.core.thread.JobFailMonitorHelper;
import com.wugui.datax.admin.core.thread.JobRegistryMonitorHelper;
import com.wugui.datax.admin.core.util.JacksonUtil;
import com.wugui.datax.admin.entity.JobGroup;
import com.wugui.datax.admin.entity.JobInfo;
import com.wugui.datax.admin.entity.JobLog;
import com.wugui.datax.admin.mapper.JobGroupMapper;
import com.wugui.datax.admin.mapper.JobInfoMapper;
import com.wugui.datax.admin.mapper.JobLogMapper;
import com.wugui.datax.admin.mapper.JobRegistryMapper;
import jakarta.mail.Address;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@ActiveProfiles("test")
@SpringBootTest(classes = DataXAdminApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class AlarmFeatureTest {

    @Autowired
    private AlarmProperties alarmProperties;

    @Autowired
    private JobAlarmer jobAlarmer;

    @Autowired
    private EmailJobAlarm emailJobAlarm;

    @Autowired
    private JobGroupMapper jobGroupMapper;

    @Autowired
    private JobInfoMapper jobInfoMapper;

    @Autowired
    private JobLogMapper jobLogMapper;

    @Autowired
    private JobRegistryMapper jobRegistryMapper;

    private static HttpServer dingTalkServer;
    private static String dingTalkBaseUrl;
    private static final List<CapturedDingTalkRequest> dingTalkRequests = new CopyOnWriteArrayList<>();
    private static final AtomicReference<String> dingTalkResponseBody = new AtomicReference<>("{\"errcode\":0,\"errmsg\":\"ok\"}");
    private static final AtomicInteger dingTalkStatusCode = new AtomicInteger(200);

    private JavaMailSender originalMailSender;
    private String originalMailHost;
    private String originalMailUsername;
    private Boolean originalMailSmtpAuth;

    private final List<MimeMessage> sentEmails = new CopyOnWriteArrayList<>();
    private final List<Integer> createdJobIds = new ArrayList<>();

    private static class CapturedDingTalkRequest {
        final String query;
        final String body;

        CapturedDingTalkRequest(String query, String body) {
            this.query = query;
            this.body = body;
        }
    }

    private class CapturingMailSender implements JavaMailSender {
        @Override
        public MimeMessage createMimeMessage() {
            return new MimeMessage(Session.getInstance(new Properties()));
        }

        @Override
        public MimeMessage createMimeMessage(InputStream contentStream) throws MailException {
            try {
                return new MimeMessage(Session.getInstance(new Properties()), contentStream);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }

        @Override
        public void send(MimeMessage mimeMessage) throws MailException {
            sentEmails.add(mimeMessage);
        }

        @Override
        public void send(MimeMessage... mimeMessages) throws MailException {
            for (MimeMessage message : mimeMessages) {
                sentEmails.add(message);
            }
        }

        @Override
        public void send(SimpleMailMessage simpleMessage) throws MailException {
            // not used
        }

        @Override
        public void send(SimpleMailMessage... simpleMessages) throws MailException {
            // not used
        }
    }

    @BeforeAll
    static void startMockDingTalkServer() throws IOException {
        dingTalkServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        dingTalkServer.createContext("/robot/send", (HttpExchange exchange) -> {
            byte[] reqBytes = exchange.getRequestBody().readAllBytes();
            String body = new String(reqBytes, StandardCharsets.UTF_8);
            URI uri = exchange.getRequestURI();
            dingTalkRequests.add(new CapturedDingTalkRequest(uri.getRawQuery(), body));

            byte[] respBytes = dingTalkResponseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(dingTalkStatusCode.get(), respBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(respBytes);
            }
        });
        dingTalkServer.start();
        dingTalkBaseUrl = "http://127.0.0.1:" + dingTalkServer.getAddress().getPort() + "/robot/send?access_token=test-token";
    }

    @AfterAll
    static void stopMockDingTalkServer() {
        if (dingTalkServer != null) {
            dingTalkServer.stop(0);
        }
    }

    @BeforeEach
    void setUp() {
        // Pause background monitor threads so test invocations are 100% deterministic
        JobFailMonitorHelper.getInstance().toStop();
        JobCompleteHelper.getInstance().toStop();
        JobRegistryMonitorHelper.getInstance().toStop();

        originalMailSender = (JavaMailSender) ReflectionTestUtils.getField(emailJobAlarm, "mailSender");
        originalMailHost = (String) ReflectionTestUtils.getField(emailJobAlarm, "mailHost");
        originalMailUsername = (String) ReflectionTestUtils.getField(emailJobAlarm, "mailUsername");
        originalMailSmtpAuth = (Boolean) ReflectionTestUtils.getField(emailJobAlarm, "mailSmtpAuth");

        resetAlarmConfigToUnconfigured();
        sentEmails.clear();
        dingTalkRequests.clear();
        dingTalkStatusCode.set(200);
        dingTalkResponseBody.set("{\"errcode\":0,\"errmsg\":\"ok\"}");
        jobAlarmer.clearQuietPeriodCache();
        JobFailMonitorHelper.getInstance().clearRetryState();
    }

    @AfterEach
    void tearDown() {
        for (Integer jobId : createdJobIds) {
            jobLogMapper.delete(jobId);
            jobInfoMapper.delete(jobId);
        }
        createdJobIds.clear();

        ReflectionTestUtils.setField(emailJobAlarm, "mailSender", originalMailSender);
        ReflectionTestUtils.setField(emailJobAlarm, "mailHost", originalMailHost);
        ReflectionTestUtils.setField(emailJobAlarm, "mailUsername", originalMailUsername);
        ReflectionTestUtils.setField(emailJobAlarm, "mailSmtpAuth", originalMailSmtpAuth);
        resetAlarmConfigToUnconfigured();
        jobAlarmer.clearQuietPeriodCache();
        JobFailMonitorHelper.getInstance().clearRetryState();
    }

    private void resetAlarmConfigToUnconfigured() {
        alarmProperties.setEnabled(true);
        alarmProperties.setOnlyAfterRetryExhausted(true);
        alarmProperties.setQuietPeriodSeconds(300);
        alarmProperties.setFailRetryMax(2);
        alarmProperties.setFailRetryIntervalSeconds(30);
        alarmProperties.setExecutorOfflineEnabled(true);

        alarmProperties.getMail().setEnabled(true);
        alarmProperties.getMail().setFrom("");
        alarmProperties.getMail().setDefaultTo("");

        alarmProperties.getDingtalk().setEnabled(true);
        alarmProperties.getDingtalk().setWebhook("");
        alarmProperties.getDingtalk().setSecret("");
        alarmProperties.getDingtalk().setAtMobiles("");
        alarmProperties.getDingtalk().setAtAll(false);

        ReflectionTestUtils.setField(emailJobAlarm, "mailSender", new CapturingMailSender());
        ReflectionTestUtils.setField(emailJobAlarm, "mailHost", "smtp.qq.com");
        ReflectionTestUtils.setField(emailJobAlarm, "mailUsername", "");
        ReflectionTestUtils.setField(emailJobAlarm, "mailSmtpAuth", true);
    }

    private JobInfo createTestJob(String desc, String alarmEmail, int retryCount) {
        Date now = new Date();
        JobInfo jobInfo = new JobInfo();
        jobInfo.setJobGroup(1);
        jobInfo.setJobCron("0 0/5 * * * ?");
        jobInfo.setJobDesc(desc);
        jobInfo.setAddTime(now);
        jobInfo.setUpdateTime(now);
        jobInfo.setUserId(1);
        jobInfo.setProjectId(1);
        jobInfo.setAlarmEmail(alarmEmail);
        jobInfo.setExecutorRouteStrategy("FIRST");
        jobInfo.setExecutorHandler("executorJobHandler");
        jobInfo.setExecutorBlockStrategy("SERIAL_EXECUTION");
        jobInfo.setExecutorTimeout(0);
        jobInfo.setExecutorFailRetryCount(retryCount);
        jobInfo.setGlueType("BEAN");
        jobInfo.setGlueUpdatetime(now);
        jobInfo.setJobJson("{}");
        jobInfoMapper.save(jobInfo);
        createdJobIds.add(jobInfo.getId());
        return jobInfo;
    }

    private JobLog createJobLog(JobInfo job, int triggerCode, String triggerMsg, int handleCode, String handleMsg,
                                int failRetryCount, String executorAddress, Date triggerTime) {
        JobLog log = new JobLog();
        log.setJobGroup(job.getJobGroup());
        log.setJobId(job.getId());
        log.setJobDesc(job.getJobDesc());
        log.setTriggerTime(triggerTime);
        log.setTriggerCode(triggerCode);
        log.setHandleCode(handleCode);
        jobLogMapper.save(log);

        log.setExecutorAddress(executorAddress);
        log.setExecutorHandler(job.getExecutorHandler());
        log.setExecutorFailRetryCount(failRetryCount);
        log.setTriggerMsg(triggerMsg);
        jobLogMapper.updateTriggerInfo(log);

        if (handleCode != 0 || handleMsg != null) {
            log.setHandleTime(new Date());
            log.setHandleCode(handleCode);
            log.setHandleMsg(handleMsg);
            jobLogMapper.updateHandleInfo(log);
        }
        return jobLogMapper.load(log.getId());
    }

    private String extractHtmlBody(MimeMessage message) throws Exception {
        Object content = message.getContent();
        if (content instanceof MimeMultipart multipart) {
            Object part0 = multipart.getBodyPart(0).getContent();
            if (part0 instanceof MimeMultipart inner) {
                return inner.getBodyPart(0).getContent().toString();
            }
            return part0.toString();
        }
        return String.valueOf(content);
    }

    @Test
    public void testUnconfiguredChannelsSilentSkipAndGlobalSwitches() {
        // 1. Neither mail nor DingTalk configured -> silent skip (alarm_status = 1), even when job has alarm_email
        JobInfo job = createTestJob("unconfigured-job", "ops@example.com", 0);
        JobLog log = createJobLog(job, 200, "ok", 500, "DataX failed", 0, "127.0.0.1:9999", new Date());

        JobFailMonitorHelper.getInstance().processOnce();

        JobLog updated = jobLogMapper.load(log.getId());
        Assertions.assertEquals(1, updated.getAlarmStatus());
        Assertions.assertTrue(sentEmails.isEmpty());
        Assertions.assertTrue(dingTalkRequests.isEmpty());

        // 2. Configure DingTalk only (mail still unconfigured) -> DingTalk succeeds independently (alarm_status = 2)
        alarmProperties.getDingtalk().setWebhook(dingTalkBaseUrl);
        JobLog log2 = createJobLog(job, 200, "ok", 500, "DataX failed 2", 0, "127.0.0.1:9999", new Date());
        JobFailMonitorHelper.getInstance().processOnce();

        Assertions.assertEquals(2, jobLogMapper.load(log2.getId()).getAlarmStatus());
        Assertions.assertEquals(1, dingTalkRequests.size());
        Assertions.assertTrue(sentEmails.isEmpty());

        // 3. Global master switch disabled -> neither channel sends
        jobAlarmer.clearQuietPeriodCache();
        alarmProperties.setEnabled(false);
        ReflectionTestUtils.setField(emailJobAlarm, "mailUsername", "sender@example.com");
        JobLog log3 = createJobLog(job, 200, "ok", 500, "DataX failed 3", 0, "127.0.0.1:9999", new Date());
        JobFailMonitorHelper.getInstance().processOnce();

        Assertions.assertEquals(1, jobLogMapper.load(log3.getId()).getAlarmStatus());
        Assertions.assertEquals(1, dingTalkRequests.size());
        Assertions.assertTrue(sentEmails.isEmpty());

        // 4. Per-channel switch: enable global + mail only, disable DingTalk
        alarmProperties.setEnabled(true);
        alarmProperties.getDingtalk().setEnabled(false);
        alarmProperties.getMail().setEnabled(true);
        JobLog log4 = createJobLog(job, 200, "ok", 500, "DataX failed 4", 0, "127.0.0.1:9999", new Date());
        JobFailMonitorHelper.getInstance().processOnce();

        Assertions.assertEquals(2, jobLogMapper.load(log4.getId()).getAlarmStatus());
        Assertions.assertEquals(1, sentEmails.size());
        Assertions.assertEquals(1, dingTalkRequests.size());
    }

    @Test
    public void testEmailFormattingRecipientsFromAddressAndAlarmTypes() throws Exception {
        ReflectionTestUtils.setField(emailJobAlarm, "mailUsername", "auth-user@example.com");
        alarmProperties.getMail().setFrom("noreply@example.com");
        alarmProperties.setQuietPeriodSeconds(0);

        JobInfo job = createTestJob("sync-orders-<prod>", " alice@example.com , , bob@example.com, ", 0);
        // Force a >= 1000 id in memory to verify no MessageFormat thousand-separator comma appears
        JobInfo bigIdJob = new JobInfo();
        bigIdJob.setId(12345);
        bigIdJob.setJobGroup(job.getJobGroup());
        bigIdJob.setJobDesc(job.getJobDesc());
        bigIdJob.setAlarmEmail(job.getAlarmEmail());

        JobLog timeoutLog = createJobLog(job, 200, "ok", IJobHandler.FAIL_TIMEOUT.getCode(),
                "Execution timed out<br><span>kill pid 99</span>", 0, "10.0.0.5:9999", new Date());

        JobAlarmer.AlarmOutcome outcome = jobAlarmer.alarmJobFail(bigIdJob, timeoutLog, true);
        Assertions.assertEquals(JobAlarmer.AlarmOutcome.SUCCESS, outcome);
        Assertions.assertEquals(2, sentEmails.size());

        MimeMessage first = sentEmails.get(0);
        Address[] fromAddresses = first.getFrom();
        Assertions.assertTrue(fromAddresses[0].toString().contains("noreply@example.com"));
        Assertions.assertEquals("alice@example.com", first.getRecipients(Message.RecipientType.TO)[0].toString());
        Assertions.assertEquals("bob@example.com", sentEmails.get(1).getRecipients(Message.RecipientType.TO)[0].toString());
        Assertions.assertTrue(first.getSubject().contains(AlarmTypeEnum.EXECUTE_TIMEOUT.getTitle()));

        String html = extractHtmlBody(first);
        Assertions.assertTrue(html.contains("<h5>") && html.contains("</h5>"));
        Assertions.assertFalse(html.contains("</span>"));
        Assertions.assertTrue(html.contains("<td>12345</td>"));
        Assertions.assertFalse(html.contains("12,345"));
        Assertions.assertTrue(html.contains("sync-orders-&lt;prod&gt;"));
        Assertions.assertTrue(html.contains("ExecutorAddress: 10.0.0.5:9999"));
        Assertions.assertTrue(html.contains("HandleCode: 502"));
        Assertions.assertTrue(html.contains("HandleMsg:<br>Execution timed out<br>kill pid 99"));

        // Verify trigger fail classification
        JobLog triggerFailLog = createJobLog(job, ReturnT.FAIL_CODE, "Connection refused", 0, null, 0, "10.0.0.6:9999", new Date());
        Assertions.assertEquals(AlarmTypeEnum.TRIGGER_FAIL, AlarmTypeEnum.resolveForJobLog(triggerFailLog));
    }

    @Test
    public void testDingTalkSigningMarkdownAndApiErrorValidation() throws Exception {
        String secret = "SECtestsecret123456";
        alarmProperties.getDingtalk().setWebhook(dingTalkBaseUrl);
        alarmProperties.getDingtalk().setSecret(secret);
        alarmProperties.getDingtalk().setAtMobiles("13800138000, 13900139000");
        alarmProperties.getDingtalk().setAtAll(false);
        alarmProperties.setQuietPeriodSeconds(0);

        JobInfo job = createTestJob("dingtalk-sync-job", "", 0);
        JobLog failLog = createJobLog(job, 200, "ok", 500,
                "DataX exit code 1<br><span style='color:red'>OOM error</span>", 0, "10.1.2.3:9999", new Date());

        JobFailMonitorHelper.getInstance().processOnce();

        Assertions.assertEquals(2, jobLogMapper.load(failLog.getId()).getAlarmStatus());
        Assertions.assertEquals(1, dingTalkRequests.size());

        CapturedDingTalkRequest req = dingTalkRequests.get(0);
        Map<String, String> queryParams = parseQuery(req.query);
        Assertions.assertEquals("test-token", queryParams.get("access_token"));
        Assertions.assertNotNull(queryParams.get("timestamp"));
        Assertions.assertNotNull(queryParams.get("sign"));

        // Recompute expected HmacSHA256 signature and verify exact match
        String stringToSign = queryParams.get("timestamp") + "\n" + secret;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String expectedEncodedSign = URLEncoder.encode(
                Base64.getEncoder().encodeToString(mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8))),
                StandardCharsets.UTF_8);
        Assertions.assertEquals(expectedEncodedSign, queryParams.get("sign"));

        Map<?, ?> payload = JacksonUtil.readValue(req.body, Map.class);
        Assertions.assertEquals("markdown", payload.get("msgtype"));
        Map<?, ?> markdown = (Map<?, ?>) payload.get("markdown");
        String text = String.valueOf(markdown.get("text"));
        Assertions.assertTrue(text.contains("dingtalk-sync-job"));
        Assertions.assertTrue(text.contains("10.1.2.3:9999"));
        Assertions.assertTrue(text.contains("DataX exit code 1"));
        Assertions.assertTrue(text.contains("OOM error"));
        Assertions.assertFalse(text.contains("<span"));
        Assertions.assertTrue(text.endsWith("\n\n@13800138000 @13900139000"));

        Map<?, ?> at = (Map<?, ?>) payload.get("at");
        Assertions.assertEquals(List.of("13800138000", "13900139000"), at.get("atMobiles"));
        Assertions.assertEquals(Boolean.FALSE, at.get("isAtAll"));

        // Verify non-zero errcode (even on HTTP 200) is detected as failure -> alarm_status = 3
        dingTalkResponseBody.set("{\"errcode\":310000,\"errmsg\":\"sign not match\"}");
        JobLog failLog2 = createJobLog(job, 200, "ok", 500, "second failure", 0, "10.1.2.3:9999", new Date());
        JobFailMonitorHelper.getInstance().processOnce();
        Assertions.assertEquals(3, jobLogMapper.load(failLog2.getId()).getAlarmStatus());
    }

    @Test
    public void testRetryExhaustedPolicyQuietPeriodAndFailedAlarmAutoRetry() throws Exception {
        alarmProperties.getDingtalk().setWebhook(dingTalkBaseUrl);
        alarmProperties.setOnlyAfterRetryExhausted(true);
        alarmProperties.setQuietPeriodSeconds(300);
        alarmProperties.setFailRetryMax(2);
        alarmProperties.setFailRetryIntervalSeconds(1);

        JobInfo job = createTestJob("policy-job", "", 1);

        // 1. Intermediate retry failure (executorFailRetryCount > 0) -> triggers job retry, skips alarm (alarm_status = 1)
        JobLog intermediateFail = createJobLog(job, 200, "init", 500, "transient error", 1, "127.0.0.1:9999", new Date());
        JobFailMonitorHelper.getInstance().processOnce();

        JobLog loadedIntermediate = jobLogMapper.load(intermediateFail.getId());
        Assertions.assertEquals(1, loadedIntermediate.getAlarmStatus());
        Assertions.assertTrue(loadedIntermediate.getTriggerMsg().contains(">>>>>>>>>>>"));
        Assertions.assertTrue(dingTalkRequests.isEmpty());

        // 2. Final failure (executorFailRetryCount == 0) -> sends alarm (alarm_status = 2)
        JobLog finalFail = createJobLog(job, 200, "retry", 500, "final error", 0, "127.0.0.1:9999", new Date());
        JobFailMonitorHelper.getInstance().processOnce();

        Assertions.assertEquals(2, jobLogMapper.load(finalFail.getId()).getAlarmStatus());
        Assertions.assertEquals(1, dingTalkRequests.size());

        // 3. Repeated failure within quiet period (300s) for same job -> suppressed (alarm_status = 1)
        JobLog suppressedFail = createJobLog(job, 200, "again", 500, "repeated error", 0, "127.0.0.1:9999", new Date());
        JobFailMonitorHelper.getInstance().processOnce();

        Assertions.assertEquals(1, jobLogMapper.load(suppressedFail.getId()).getAlarmStatus());
        Assertions.assertEquals(1, dingTalkRequests.size());

        // 4. Failed alarm auto-retry with backoff (without re-triggering job execution)
        JobInfo job2 = createTestJob("retry-alarm-job", "", 0);
        dingTalkResponseBody.set("{\"errcode\":310000,\"errmsg\":\"rate limit\"}");
        JobLog retryAlarmLog = createJobLog(job2, 200, "run", 500, "boom", 0, "127.0.0.1:9999", new Date());
        JobFailMonitorHelper.getInstance().processOnce();

        Assertions.assertEquals(3, jobLogMapper.load(retryAlarmLog.getId()).getAlarmStatus());
        Assertions.assertEquals(2, dingTalkRequests.size());

        // Immediately before backoff interval (1s) -> should not retry yet
        JobFailMonitorHelper.getInstance().processOnce();
        Assertions.assertEquals(2, dingTalkRequests.size());

        // Wait for 1s backoff, switch DingTalk server back to ok -> retry succeeds and turns alarm_status into 2
        Thread.sleep(1150L);
        dingTalkResponseBody.set("{\"errcode\":0,\"errmsg\":\"ok\"}");
        JobFailMonitorHelper.getInstance().processOnce();

        Assertions.assertEquals(2, jobLogMapper.load(retryAlarmLog.getId()).getAlarmStatus());
        Assertions.assertEquals(3, dingTalkRequests.size());
    }

    @Test
    public void testLostJobDetectionAndExecutorOfflineAlarm() throws Exception {
        alarmProperties.getDingtalk().setWebhook(dingTalkBaseUrl);
        alarmProperties.getMail().setDefaultTo("oncall@example.com");
        ReflectionTestUtils.setField(emailJobAlarm, "mailUsername", "bot@example.com");
        alarmProperties.setQuietPeriodSeconds(0);

        String onlineAddr = "127.0.0.1:19991";
        String offlineAddr = "127.0.0.1:19992";
        Date now = new Date();
        Date twentyMinAgo = new Date(now.getTime() - 20 * 60 * 1000L);

        // Register online executor only (offlineAddr has no active registry)
        jobRegistryMapper.registrySave(RegistryConfig.RegistType.EXECUTOR.name(), "datax-executor", onlineAddr, 0.1, 0.2, 0.3, now);
        // Register a dead executor whose heartbeat expired 5 minutes ago
        Date fiveMinAgo = new Date(now.getTime() - 5 * 60 * 1000L);
        String deadAddr = "127.0.0.1:19993";
        jobRegistryMapper.registrySave(RegistryConfig.RegistType.EXECUTOR.name(), "datax-executor", deadAddr, 0.1, 0.2, 0.3, fiveMinAgo);

        try {
            // 1. Test lost job detection
            JobInfo jobOnline = createTestJob("long-running-online-job", "", 0);
            JobLog onlineRunningLog = createJobLog(jobOnline, 200, "ok", 0, null, 0, onlineAddr, twentyMinAgo);

            JobInfo jobLost = createTestJob("lost-executor-job", "owner@example.com", 0);
            JobLog lostRunningLog = createJobLog(jobLost, 200, "ok", 0, null, 0, offlineAddr, twentyMinAgo);

            JobCompleteHelper.getInstance().checkLostJobsOnce();

            // Online executor's long-running job MUST remain running (handle_code = 0)
            Assertions.assertEquals(0, jobLogMapper.load(onlineRunningLog.getId()).getHandleCode());

            // Offline executor's stuck job MUST be marked failed (handle_code = 500)
            JobLog markedLost = jobLogMapper.load(lostRunningLog.getId());
            Assertions.assertEquals(ReturnT.FAIL_CODE, markedLost.getHandleCode());
            Assertions.assertEquals(AlarmTypeEnum.JOB_LOST, AlarmTypeEnum.resolveForJobLog(markedLost));
            Assertions.assertEquals(ReturnT.FAIL_CODE, jobInfoMapper.loadById(jobLost.getId()).getLastHandleCode());

            // Fail monitor picks up the lost job and dispatches both DingTalk and email alarms
            JobFailMonitorHelper.getInstance().processOnce();
            Assertions.assertEquals(2, jobLogMapper.load(lostRunningLog.getId()).getAlarmStatus());
            Assertions.assertEquals(1, dingTalkRequests.size());
            Assertions.assertTrue(dingTalkRequests.get(0).body.contains(AlarmTypeEnum.JOB_LOST.getTitle()));
            Assertions.assertEquals(1, sentEmails.size());
            Assertions.assertEquals("owner@example.com", sentEmails.get(0).getRecipients(Message.RecipientType.TO)[0].toString());

            // 2. Test executor heartbeat timeout offline alarm
            dingTalkRequests.clear();
            sentEmails.clear();

            JobRegistryMonitorHelper.getInstance().refreshRegistryOnce();

            JobGroup group = jobGroupMapper.load(1);
            Assertions.assertEquals(onlineAddr, group.getAddressList());
            Assertions.assertEquals(1, dingTalkRequests.size());
            Assertions.assertTrue(dingTalkRequests.get(0).body.contains(deadAddr));
            Assertions.assertTrue(dingTalkRequests.get(0).body.contains(onlineAddr));
            Assertions.assertEquals(1, sentEmails.size());
            Assertions.assertEquals("oncall@example.com", sentEmails.get(0).getRecipients(Message.RecipientType.TO)[0].toString());
            Assertions.assertTrue(extractHtmlBody(sentEmails.get(0)).contains(deadAddr));
        } finally {
            jobRegistryMapper.registryDelete(RegistryConfig.RegistType.EXECUTOR.name(), "datax-executor", onlineAddr);
            jobRegistryMapper.registryDelete(RegistryConfig.RegistType.EXECUTOR.name(), "datax-executor", deadAddr);
        }
    }

    private Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> result = new HashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return result;
        }
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                // Keep raw encoded value for sign comparison
                String v = pair.substring(idx + 1);
                result.put(k, v);
            }
        }
        return result;
    }
}
