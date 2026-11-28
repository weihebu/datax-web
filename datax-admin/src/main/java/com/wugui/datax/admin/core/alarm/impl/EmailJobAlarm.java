package com.wugui.datax.admin.core.alarm.impl;

import com.wugui.datatx.core.biz.model.ReturnT;
import com.wugui.datatx.core.util.DateUtil;
import com.wugui.datax.admin.core.alarm.AlarmProperties;
import com.wugui.datax.admin.core.alarm.AlarmTypeEnum;
import com.wugui.datax.admin.core.alarm.JobAlarm;
import com.wugui.datax.admin.core.util.I18nUtil;
import com.wugui.datax.admin.entity.JobGroup;
import com.wugui.datax.admin.entity.JobInfo;
import com.wugui.datax.admin.entity.JobLog;
import com.wugui.datax.admin.entity.JobRegistry;
import jakarta.annotation.Resource;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Email alarm channel implementation with configurable sender, safe HTML rendering, and silent skip when unconfigured.
 */
@Component
public class EmailJobAlarm implements JobAlarm {

    private static final Logger logger = LoggerFactory.getLogger(EmailJobAlarm.class);

    @Resource
    private AlarmProperties alarmProperties;

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.properties.mail.smtp.auth:true}")
    private boolean mailSmtpAuth;

    @Override
    public String getName() {
        return "email";
    }

    @Override
    public boolean isJobAlarmApplicable(JobInfo info, JobLog jobLog) {
        return isMailReady() && !resolveJobRecipients(info).isEmpty();
    }

    @Override
    public boolean isExecutorAlarmApplicable() {
        return isMailReady() && !parseRecipients(alarmProperties.getMail().getDefaultTo()).isEmpty();
    }

    @Override
    public boolean doJobAlarm(JobInfo info, JobLog jobLog, JobGroup group, AlarmTypeEnum alarmType) {
        Set<String> recipients = resolveJobRecipients(info);
        if (!isMailReady() || recipients.isEmpty()) {
            return true;
        }

        String title = getI18nOrDefault("jobconf_monitor", "任务调度中心监控报警") + " - " + alarmType.getTitle();
        String htmlContent = buildJobFailHtml(info, jobLog, group, alarmType);
        return sendEmails(recipients, title, htmlContent, "jobLogId=" + jobLog.getId());
    }

    @Override
    public boolean doExecutorOfflineAlarm(JobGroup group, JobRegistry deadRegistry, List<String> remainingAddresses) {
        Set<String> recipients = parseRecipients(alarmProperties.getMail().getDefaultTo());
        if (!isMailReady() || recipients.isEmpty()) {
            return true;
        }

        String title = getI18nOrDefault("jobconf_monitor", "任务调度中心监控报警")
                + " - " + AlarmTypeEnum.EXECUTOR_OFFLINE.getTitle();
        String htmlContent = buildExecutorOfflineHtml(group, deadRegistry, remainingAddresses);
        String context = "app=" + deadRegistry.getRegistryKey() + ", addr=" + deadRegistry.getRegistryValue();
        return sendEmails(recipients, title, htmlContent, context);
    }

    public boolean isMailReady() {
        if (!alarmProperties.getMail().isEnabled()) {
            return false;
        }
        if (mailSender == null || !StringUtils.hasText(mailHost)) {
            return false;
        }
        if (!StringUtils.hasText(resolveFromAddress())) {
            return false;
        }
        if (mailSmtpAuth && !StringUtils.hasText(mailUsername)) {
            return false;
        }
        return true;
    }

    public String resolveFromAddress() {
        String customFrom = alarmProperties.getMail().getFrom();
        if (StringUtils.hasText(customFrom)) {
            return customFrom.trim();
        }
        return mailUsername != null ? mailUsername.trim() : "";
    }

    Set<String> resolveJobRecipients(JobInfo info) {
        Set<String> recipients = parseRecipients(info != null ? info.getAlarmEmail() : null);
        if (!recipients.isEmpty()) {
            return recipients;
        }
        return parseRecipients(alarmProperties.getMail().getDefaultTo());
    }

    private Set<String> parseRecipients(String raw) {
        Set<String> result = new LinkedHashSet<>();
        if (!StringUtils.hasText(raw)) {
            return result;
        }
        for (String item : raw.split(",")) {
            String trimmed = item.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
    }

    private boolean sendEmails(Set<String> recipients, String subject, String htmlContent, String context) {
        String from = resolveFromAddress();
        String personal = getI18nOrDefault("admin_name_full", "DataX-Web");
        boolean allSuccess = true;
        for (String recipient : recipients) {
            try {
                MimeMessage mimeMessage = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
                helper.setFrom(from, personal);
                helper.setTo(recipient);
                helper.setSubject(subject);
                helper.setText(htmlContent, true);
                mailSender.send(mimeMessage);
            } catch (Exception e) {
                logger.error(">>>>>>>>>>> datax-web, email alarm send error, to={}, {}", recipient, context, e);
                allSuccess = false;
            }
        }
        return allSuccess;
    }

    String buildJobFailHtml(JobInfo info, JobLog jobLog, JobGroup group, AlarmTypeEnum alarmType) {
        String detailTitle = getI18nOrDefault("jobconf_monitor_detail", "监控告警明细");
        String groupLabel = getI18nOrDefault("jobinfo_field_jobgroup", "执行器");
        String jobIdLabel = getI18nOrDefault("jobinfo_field_id", "任务ID");
        String jobDescLabel = getI18nOrDefault("jobinfo_field_jobdesc", "任务描述");
        String alarmTitleLabel = getI18nOrDefault("jobconf_monitor_alarm_title", "告警类型");
        String alarmContentLabel = getI18nOrDefault("jobconf_monitor_alarm_content", "告警内容");

        String groupTitle = group != null && StringUtils.hasText(group.getTitle()) ? group.getTitle() : "-";
        int jobId = info != null ? info.getId() : jobLog.getJobId();
        String jobDesc = info != null && StringUtils.hasText(info.getJobDesc())
                ? info.getJobDesc()
                : (StringUtils.hasText(jobLog.getJobDesc()) ? jobLog.getJobDesc() : "-");

        StringBuilder content = new StringBuilder();
        content.append("LogId: ").append(jobLog.getId());
        if (StringUtils.hasText(jobLog.getExecutorAddress())) {
            content.append("<br>ExecutorAddress: ").append(escapeHtml(jobLog.getExecutorAddress()));
        }
        if (jobLog.getTriggerTime() != null) {
            content.append("<br>TriggerTime: ").append(formatDate(jobLog.getTriggerTime()));
        }
        if (jobLog.getHandleTime() != null) {
            content.append("<br>HandleTime: ").append(formatDate(jobLog.getHandleTime()));
        }
        if (jobLog.getTriggerCode() != ReturnT.SUCCESS_CODE) {
            content.append("<br>TriggerCode: ").append(jobLog.getTriggerCode());
            if (StringUtils.hasText(jobLog.getTriggerMsg())) {
                content.append("<br>TriggerMsg:<br>").append(sanitizeDetailHtml(jobLog.getTriggerMsg()));
            }
        }
        if (jobLog.getHandleCode() > 0 && jobLog.getHandleCode() != ReturnT.SUCCESS_CODE) {
            content.append("<br>HandleCode: ").append(jobLog.getHandleCode());
            if (StringUtils.hasText(jobLog.getHandleMsg())) {
                content.append("<br>HandleMsg:<br>").append(sanitizeDetailHtml(jobLog.getHandleMsg()));
            }
        }

        StringBuilder html = new StringBuilder();
        html.append("<h5>").append(escapeHtml(detailTitle)).append("：</h5>")
                .append("<table border=\"1\" cellpadding=\"4\" style=\"border-collapse:collapse; width:90%;\" >\n")
                .append("   <thead style=\"font-weight: bold;color: #ffffff;background-color: #ff8c00;\" >\n")
                .append("      <tr>\n")
                .append("         <td width=\"15%\" >").append(escapeHtml(groupLabel)).append("</td>\n")
                .append("         <td width=\"10%\" >").append(escapeHtml(jobIdLabel)).append("</td>\n")
                .append("         <td width=\"20%\" >").append(escapeHtml(jobDescLabel)).append("</td>\n")
                .append("         <td width=\"15%\" >").append(escapeHtml(alarmTitleLabel)).append("</td>\n")
                .append("         <td width=\"40%\" >").append(escapeHtml(alarmContentLabel)).append("</td>\n")
                .append("      </tr>\n")
                .append("   </thead>\n")
                .append("   <tbody>\n")
                .append("      <tr>\n")
                .append("         <td>").append(escapeHtml(groupTitle)).append("</td>\n")
                .append("         <td>").append(jobId).append("</td>\n")
                .append("         <td>").append(escapeHtml(jobDesc)).append("</td>\n")
                .append("         <td>").append(escapeHtml(alarmType.getTitle())).append("</td>\n")
                .append("         <td>").append(content).append("</td>\n")
                .append("      </tr>\n")
                .append("   </tbody>\n")
                .append("</table>");
        return html.toString();
    }

    String buildExecutorOfflineHtml(JobGroup group, JobRegistry deadRegistry, List<String> remainingAddresses) {
        String detailTitle = getI18nOrDefault("jobconf_monitor_detail", "监控告警明细");
        String groupTitle = group != null && StringUtils.hasText(group.getTitle()) ? group.getTitle() : deadRegistry.getRegistryKey();
        String remainingStr = (remainingAddresses == null || remainingAddresses.isEmpty())
                ? "0 (无在线节点)"
                : remainingAddresses.size() + " (" + String.join(", ", remainingAddresses) + ")";

        StringBuilder html = new StringBuilder();
        html.append("<h5>").append(escapeHtml(detailTitle)).append("：</h5>")
                .append("<table border=\"1\" cellpadding=\"4\" style=\"border-collapse:collapse; width:90%;\" >\n")
                .append("   <thead style=\"font-weight: bold;color: #ffffff;background-color: #d9534f;\" >\n")
                .append("      <tr>\n")
                .append("         <td width=\"18%\" >执行器名称</td>\n")
                .append("         <td width=\"18%\" >AppName</td>\n")
                .append("         <td width=\"20%\" >下线节点地址</td>\n")
                .append("         <td width=\"18%\" >告警类型</td>\n")
                .append("         <td width=\"26%\" >告警明细</td>\n")
                .append("      </tr>\n")
                .append("   </thead>\n")
                .append("   <tbody>\n")
                .append("      <tr>\n")
                .append("         <td>").append(escapeHtml(groupTitle)).append("</td>\n")
                .append("         <td>").append(escapeHtml(deadRegistry.getRegistryKey())).append("</td>\n")
                .append("         <td>").append(escapeHtml(deadRegistry.getRegistryValue())).append("</td>\n")
                .append("         <td>").append(escapeHtml(AlarmTypeEnum.EXECUTOR_OFFLINE.getTitle())).append("</td>\n")
                .append("         <td>最后心跳时间: ").append(formatDate(deadRegistry.getUpdateTime()))
                .append("<br>当前剩余在线节点: ").append(escapeHtml(remainingStr)).append("</td>\n")
                .append("      </tr>\n")
                .append("   </tbody>\n")
                .append("</table>");
        return html.toString();
    }

    private String sanitizeDetailHtml(String raw) {
        if (raw == null) {
            return "";
        }
        String normalized = raw.replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("<[^>]+>", "");
        String escaped = escapeHtml(normalized).replace("\n", "<br>");
        if (escaped.length() > 3000) {
            return escaped.substring(0, 3000) + "...(truncated)";
        }
        return escaped;
    }

    private String escapeHtml(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private String formatDate(Date date) {
        return date != null ? DateUtil.formatDateTime(date) : "-";
    }

    private String getI18nOrDefault(String key, String defaultVal) {
        try {
            String value = I18nUtil.getString(key);
            if (StringUtils.hasText(value)) {
                return value;
            }
        } catch (Exception ignored) {
            // fallback when i18n is unavailable
        }
        return defaultVal;
    }

    // Package-private setters for unit tests
    void setMailSender(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    void setMailHost(String mailHost) {
        this.mailHost = mailHost;
    }

    void setMailUsername(String mailUsername) {
        this.mailUsername = mailUsername;
    }

    void setMailSmtpAuth(boolean mailSmtpAuth) {
        this.mailSmtpAuth = mailSmtpAuth;
    }
}
