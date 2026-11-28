package com.wugui.datax.admin.core.alarm;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Alarm global switches, strategy, and channel properties.
 */
@Data
@Component
@ConfigurationProperties(prefix = "datax.alarm")
public class AlarmProperties {

    /**
     * Global master switch for all alarms. When false, no alarms are sent while job retry still works normally.
     */
    private boolean enabled = true;

    /**
     * When true, only send job failure alarms after executor fail retries are exhausted.
     */
    private boolean onlyAfterRetryExhausted = true;

    /**
     * Quiet period (seconds) to suppress repeated alarms for the same job or executor node. <= 0 disables suppression.
     */
    private long quietPeriodSeconds = 300;

    /**
     * Max automatic resend attempts when an alarm fails (alarm_status = 3). <= 0 disables auto retry.
     */
    private int failRetryMax = 2;

    /**
     * Base backoff interval (seconds) for resending failed alarms (exponential backoff: interval * 2^(attempt-1)).
     */
    private long failRetryIntervalSeconds = 30;

    /**
     * Whether to send alarms when an auto-registered executor node heartbeat times out and goes offline.
     */
    private boolean executorOfflineEnabled = true;

    private Mail mail = new Mail();

    private Dingtalk dingtalk = new Dingtalk();

    @Data
    public static class Mail {
        /**
         * Mail alarm channel switch.
         */
        private boolean enabled = true;

        /**
         * Explicit sender email address. Falls back to spring.mail.username when blank.
         */
        private String from = "";

        /**
         * Default recipient email list (comma-separated), used for executor offline alarms and fallback for jobs without alarm_email.
         */
        private String defaultTo = "";
    }

    @Data
    public static class Dingtalk {
        /**
         * DingTalk robot alarm channel switch.
         */
        private boolean enabled = true;

        /**
         * Global DingTalk custom robot webhook URL.
         */
        private String webhook = "";

        /**
         * Optional DingTalk robot signing secret (starts with SEC).
         */
        private String secret = "";

        /**
         * Mobile numbers to @mention (comma-separated).
         */
        private String atMobiles = "";

        /**
         * Whether to @all in DingTalk group.
         */
        private boolean atAll = false;
    }
}
