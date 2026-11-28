package com.wugui.datax.admin.core.alarm.impl;

import com.wugui.datatx.core.biz.model.ReturnT;
import com.wugui.datatx.core.util.DateUtil;
import com.wugui.datax.admin.core.alarm.AlarmProperties;
import com.wugui.datax.admin.core.alarm.AlarmTypeEnum;
import com.wugui.datax.admin.core.alarm.JobAlarm;
import com.wugui.datax.admin.core.util.JacksonUtil;
import com.wugui.datax.admin.entity.JobGroup;
import com.wugui.datax.admin.entity.JobInfo;
import com.wugui.datax.admin.entity.JobLog;
import com.wugui.datax.admin.entity.JobRegistry;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Global DingTalk custom robot alarm channel using JDK HttpClient, supporting HmacSHA256 signing and Markdown cards.
 */
@Component
public class DingTalkJobAlarm implements JobAlarm {

    private static final Logger logger = LoggerFactory.getLogger(DingTalkJobAlarm.class);
    private static final int MAX_DETAIL_LENGTH = 1000;

    @Resource
    private AlarmProperties alarmProperties;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Override
    public String getName() {
        return "dingtalk";
    }

    @Override
    public boolean isJobAlarmApplicable(JobInfo info, JobLog jobLog) {
        return isReady();
    }

    @Override
    public boolean isExecutorAlarmApplicable() {
        return isReady();
    }

    public boolean isReady() {
        AlarmProperties.Dingtalk cfg = alarmProperties.getDingtalk();
        return cfg != null && cfg.isEnabled() && StringUtils.hasText(cfg.getWebhook());
    }

    @Override
    public boolean doJobAlarm(JobInfo info, JobLog jobLog, JobGroup group, AlarmTypeEnum alarmType) {
        if (!isReady()) {
            return true;
        }
        String title = "DataX-Web 告警: " + alarmType.getTitle();
        String markdownText = buildJobFailMarkdown(info, jobLog, group, alarmType);
        return sendMarkdown(title, markdownText, "jobLogId=" + jobLog.getId());
    }

    @Override
    public boolean doExecutorOfflineAlarm(JobGroup group, JobRegistry deadRegistry, List<String> remainingAddresses) {
        if (!isReady()) {
            return true;
        }
        String title = "DataX-Web 告警: " + AlarmTypeEnum.EXECUTOR_OFFLINE.getTitle();
        String markdownText = buildExecutorOfflineMarkdown(group, deadRegistry, remainingAddresses);
        String context = "app=" + deadRegistry.getRegistryKey() + ", addr=" + deadRegistry.getRegistryValue();
        return sendMarkdown(title, markdownText, context);
    }

    /**
     * Build DingTalk robot webhook URL with HmacSHA256 timestamp/sign query parameters when secret is configured.
     */
    public static String buildSignedUrl(String webhook, String secret, long timestamp) throws Exception {
        String trimmedWebhook = webhook.trim();
        if (!StringUtils.hasText(secret)) {
            return trimmedWebhook;
        }
        String trimmedSecret = secret.trim();
        String stringToSign = timestamp + "\n" + trimmedSecret;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(trimmedSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] signData = mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8));
        String sign = URLEncoder.encode(Base64.getEncoder().encodeToString(signData), StandardCharsets.UTF_8);
        String separator = trimmedWebhook.contains("?") ? "&" : "?";
        return trimmedWebhook + separator + "timestamp=" + timestamp + "&sign=" + sign;
    }

    private boolean sendMarkdown(String title, String markdownText, String context) {
        AlarmProperties.Dingtalk cfg = alarmProperties.getDingtalk();
        try {
            String requestUrl = buildSignedUrl(cfg.getWebhook(), cfg.getSecret(), System.currentTimeMillis());
            List<String> atMobiles = parseAtMobiles(cfg.getAtMobiles());

            String finalText = markdownText;
            if (!atMobiles.isEmpty()) {
                StringBuilder atLine = new StringBuilder();
                for (String mobile : atMobiles) {
                    if (atLine.length() > 0) {
                        atLine.append(" ");
                    }
                    atLine.append("@").append(mobile);
                }
                finalText = finalText + "\n\n" + atLine;
            }

            Map<String, Object> markdown = new LinkedHashMap<>();
            markdown.put("title", title);
            markdown.put("text", finalText);

            Map<String, Object> at = new LinkedHashMap<>();
            at.put("atMobiles", atMobiles);
            at.put("isAtAll", cfg.isAtAll());

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("msgtype", "markdown");
            payload.put("markdown", markdown);
            payload.put("at", at);

            String body = JacksonUtil.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(requestUrl))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                logger.error(">>>>>>>>>>> datax-web, dingtalk alarm http error, status={}, body={}, {}",
                        response.statusCode(), response.body(), context);
                return false;
            }

            Map<?, ?> respMap = JacksonUtil.readValue(response.body(), Map.class);
            if (respMap == null || !(respMap.get("errcode") instanceof Number)
                    || ((Number) respMap.get("errcode")).intValue() != 0) {
                logger.error(">>>>>>>>>>> datax-web, dingtalk alarm api error, body={}, {}", response.body(), context);
                return false;
            }
            return true;
        } catch (Exception e) {
            logger.error(">>>>>>>>>>> datax-web, dingtalk alarm send error, {}", context, e);
            return false;
        }
    }

    String buildJobFailMarkdown(JobInfo info, JobLog jobLog, JobGroup group, AlarmTypeEnum alarmType) {
        String groupTitle = group != null && StringUtils.hasText(group.getTitle()) ? group.getTitle() : "-";
        int jobId = info != null ? info.getId() : jobLog.getJobId();
        String jobDesc = info != null && StringUtils.hasText(info.getJobDesc())
                ? info.getJobDesc()
                : (StringUtils.hasText(jobLog.getJobDesc()) ? jobLog.getJobDesc() : "-");

        StringBuilder sb = new StringBuilder();
        sb.append("### DataX-Web 任务监控告警\n\n")
                .append("- **告警类型**: ").append(alarmType.getTitle()).append("\n")
                .append("- **执行器**: ").append(groupTitle).append("\n")
                .append("- **任务ID**: ").append(jobId).append("\n")
                .append("- **任务描述**: ").append(jobDesc).append("\n")
                .append("- **日志ID**: ").append(jobLog.getId()).append("\n");
        if (StringUtils.hasText(jobLog.getExecutorAddress())) {
            sb.append("- **执行器地址**: ").append(jobLog.getExecutorAddress()).append("\n");
        }
        sb.append("- **触发时间**: ").append(formatDate(jobLog.getTriggerTime())).append("\n");
        if (jobLog.getHandleTime() != null) {
            sb.append("- **执行时间**: ").append(formatDate(jobLog.getHandleTime())).append("\n");
        }

        StringBuilder detail = new StringBuilder();
        if (jobLog.getTriggerCode() != ReturnT.SUCCESS_CODE) {
            detail.append("TriggerCode=").append(jobLog.getTriggerCode());
            if (StringUtils.hasText(jobLog.getTriggerMsg())) {
                detail.append("\n").append(cleanHtmlToPlainText(jobLog.getTriggerMsg()));
            }
        }
        if (jobLog.getHandleCode() > 0 && jobLog.getHandleCode() != ReturnT.SUCCESS_CODE) {
            if (detail.length() > 0) {
                detail.append("\n");
            }
            detail.append("HandleCode=").append(jobLog.getHandleCode());
            if (StringUtils.hasText(jobLog.getHandleMsg())) {
                detail.append("\n").append(cleanHtmlToPlainText(jobLog.getHandleMsg()));
            }
        }
        if (detail.length() > 0) {
            String summary = detail.toString();
            if (summary.length() > MAX_DETAIL_LENGTH) {
                summary = summary.substring(0, MAX_DETAIL_LENGTH) + "...(truncated)";
            }
            sb.append("\n> **失败明细**:\n>\n> ")
                    .append(summary.replace("\n", "\n> "));
        }
        return sb.toString();
    }

    String buildExecutorOfflineMarkdown(JobGroup group, JobRegistry deadRegistry, List<String> remainingAddresses) {
        String groupTitle = group != null && StringUtils.hasText(group.getTitle())
                ? group.getTitle()
                : deadRegistry.getRegistryKey();
        String remainingStr = (remainingAddresses == null || remainingAddresses.isEmpty())
                ? "0 (无在线节点)"
                : remainingAddresses.size() + " (" + String.join(", ", remainingAddresses) + ")";

        return "### DataX-Web 执行器下线告警\n\n"
                + "- **告警类型**: " + AlarmTypeEnum.EXECUTOR_OFFLINE.getTitle() + "\n"
                + "- **执行器名称**: " + groupTitle + "\n"
                + "- **AppName**: " + deadRegistry.getRegistryKey() + "\n"
                + "- **下线节点地址**: " + deadRegistry.getRegistryValue() + "\n"
                + "- **最后心跳时间**: " + formatDate(deadRegistry.getUpdateTime()) + "\n"
                + "- **当前剩余在线节点**: " + remainingStr;
    }

    private List<String> parseAtMobiles(String raw) {
        List<String> list = new ArrayList<>();
        if (!StringUtils.hasText(raw)) {
            return list;
        }
        for (String item : raw.split(",")) {
            String trimmed = item.trim();
            if (!trimmed.isEmpty()) {
                list.add(trimmed);
            }
        }
        return list;
    }

    private String cleanHtmlToPlainText(String html) {
        if (html == null) {
            return "";
        }
        return html.replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("<[^>]+>", "")
                .replace("&nbsp;", " ")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&")
                .replaceAll("\n{3,}", "\n\n")
                .trim();
    }

    private String formatDate(Date date) {
        return date != null ? DateUtil.formatDateTime(date) : "-";
    }
}
