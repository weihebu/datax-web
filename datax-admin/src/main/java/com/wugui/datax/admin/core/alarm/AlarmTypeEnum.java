package com.wugui.datax.admin.core.alarm;

import com.wugui.datatx.core.biz.model.ReturnT;
import com.wugui.datatx.core.handler.IJobHandler;
import com.wugui.datax.admin.core.util.I18nUtil;
import com.wugui.datax.admin.entity.JobLog;

/**
 * Alarm event classification for DataX-Web monitor alerts.
 */
public enum AlarmTypeEnum {

    TRIGGER_FAIL("jobconf_monitor_alarm_type_trigger", "调度失败"),
    EXECUTE_FAIL("jobconf_monitor_alarm_type_execute", "执行失败"),
    EXECUTE_TIMEOUT("jobconf_monitor_alarm_type_timeout", "执行超时"),
    JOB_LOST("jobconf_monitor_alarm_type_lost", "任务结果丢失（执行器失联）"),
    EXECUTOR_OFFLINE("jobconf_monitor_alarm_type_executor_offline", "执行器节点下线");

    private final String i18nKey;
    private final String defaultTitle;

    AlarmTypeEnum(String i18nKey, String defaultTitle) {
        this.i18nKey = i18nKey;
        this.defaultTitle = defaultTitle;
    }

    public String getTitle() {
        try {
            String value = I18nUtil.getString(i18nKey);
            if (value != null && !value.trim().isEmpty()) {
                return value;
            }
        } catch (Exception ignored) {
            // fallback when i18n is not yet initialized
        }
        return defaultTitle;
    }

    /**
     * Classify a failed job log into trigger failure, timeout, lost job, or execution failure.
     */
    public static AlarmTypeEnum resolveForJobLog(JobLog jobLog) {
        if (jobLog == null) {
            return EXECUTE_FAIL;
        }
        if (jobLog.getTriggerCode() != ReturnT.SUCCESS_CODE) {
            return TRIGGER_FAIL;
        }
        if (jobLog.getHandleCode() == IJobHandler.FAIL_TIMEOUT.getCode()) {
            return EXECUTE_TIMEOUT;
        }
        String handleMsg = jobLog.getHandleMsg();
        if (handleMsg != null) {
            String lostKey = null;
            try {
                lostKey = I18nUtil.getString("joblog_lost_fail");
            } catch (Exception ignored) {
                // fallback to literal check
            }
            if ((lostKey != null && !lostKey.isEmpty() && handleMsg.contains(lostKey))
                    || handleMsg.contains("任务结果丢失")
                    || handleMsg.contains("Job result lost")) {
                return JOB_LOST;
            }
        }
        return EXECUTE_FAIL;
    }
}
