package com.wugui.datax.admin.core.alarm;

import com.wugui.datax.admin.entity.JobGroup;
import com.wugui.datax.admin.entity.JobInfo;
import com.wugui.datax.admin.entity.JobLog;
import com.wugui.datax.admin.entity.JobRegistry;
import com.wugui.datax.admin.mapper.JobGroupMapper;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Central alarm coordinator supporting global switch, quiet-period suppression, and multi-channel dispatch.
 */
@Component
public class JobAlarmer {

    private static final Logger logger = LoggerFactory.getLogger(JobAlarmer.class);
    private static final int MAX_QUIET_CACHE_SIZE = 1000;

    public enum AlarmOutcome {
        /** No channel enabled/configured or global alarm switch disabled (alarm_status = 1). */
        NONE_REQUIRED,
        /** Suppressed by quiet period window (alarm_status = 1). */
        SUPPRESSED,
        /** All applicable channels sent successfully (alarm_status = 2). */
        SUCCESS,
        /** One or more applicable channels failed to send (alarm_status = 3). */
        FAIL
    }

    @Resource
    private AlarmProperties alarmProperties;

    @Resource
    private JobGroupMapper jobGroupMapper;

    @Autowired(required = false)
    private List<JobAlarm> jobAlarmList = Collections.emptyList();

    /**
     * Tracks last successful alarm epoch millis per quiet key (job:<id> or executor:<app>@<addr>).
     */
    private final ConcurrentHashMap<String, Long> lastAlarmTimeMap = new ConcurrentHashMap<>();

    public AlarmOutcome alarmJobFail(JobInfo info, JobLog jobLog) {
        return alarmJobFail(info, jobLog, false);
    }

    /**
     * Dispatch job failure alarm across all applicable channels.
     *
     * @param info              job metadata (may be null if job was deleted)
     * @param jobLog            failed job log
     * @param bypassQuietPeriod true when retrying a previously failed alarm for the same log
     */
    public AlarmOutcome alarmJobFail(JobInfo info, JobLog jobLog, boolean bypassQuietPeriod) {
        if (!alarmProperties.isEnabled()) {
            logger.debug(">>>>>>>>>>> datax-web alarm disabled globally, skip job alarm. jobLogId={}", jobLog.getId());
            return AlarmOutcome.NONE_REQUIRED;
        }

        List<JobAlarm> applicable = new ArrayList<>();
        if (jobAlarmList != null) {
            for (JobAlarm alarm : jobAlarmList) {
                if (alarm.isJobAlarmApplicable(info, jobLog)) {
                    applicable.add(alarm);
                }
            }
        }
        if (applicable.isEmpty()) {
            return AlarmOutcome.NONE_REQUIRED;
        }

        int jobId = info != null ? info.getId() : jobLog.getJobId();
        String quietKey = "job:" + jobId;
        long now = System.currentTimeMillis();
        if (!bypassQuietPeriod && isSuppressed(quietKey, now)) {
            logger.info(">>>>>>>>>>> datax-web job alarm suppressed by quiet period ({}s), jobId={}, jobLogId={}",
                    alarmProperties.getQuietPeriodSeconds(), jobId, jobLog.getId());
            return AlarmOutcome.SUPPRESSED;
        }

        int groupId = info != null ? info.getJobGroup() : jobLog.getJobGroup();
        JobGroup group = groupId > 0 ? jobGroupMapper.load(groupId) : null;
        AlarmTypeEnum alarmType = AlarmTypeEnum.resolveForJobLog(jobLog);

        boolean allSuccess = true;
        for (JobAlarm alarm : applicable) {
            try {
                boolean result = alarm.doJobAlarm(info, jobLog, group, alarmType);
                if (!result) {
                    allSuccess = false;
                }
            } catch (Exception e) {
                allSuccess = false;
                logger.error(">>>>>>>>>>> datax-web job alarm channel [{}] error, jobLogId={}",
                        alarm.getName(), jobLog.getId(), e);
            }
        }

        if (allSuccess) {
            recordQuietTime(quietKey, now);
            return AlarmOutcome.SUCCESS;
        }
        return AlarmOutcome.FAIL;
    }

    /**
     * Dispatch executor node offline alarm across all applicable channels.
     */
    public AlarmOutcome alarmExecutorOffline(JobGroup group, JobRegistry deadRegistry, List<String> remainingAddresses) {
        if (!alarmProperties.isEnabled() || !alarmProperties.isExecutorOfflineEnabled()) {
            return AlarmOutcome.NONE_REQUIRED;
        }
        if (deadRegistry == null) {
            return AlarmOutcome.NONE_REQUIRED;
        }

        List<JobAlarm> applicable = new ArrayList<>();
        if (jobAlarmList != null) {
            for (JobAlarm alarm : jobAlarmList) {
                if (alarm.isExecutorAlarmApplicable()) {
                    applicable.add(alarm);
                }
            }
        }
        if (applicable.isEmpty()) {
            return AlarmOutcome.NONE_REQUIRED;
        }

        String quietKey = "executor:" + deadRegistry.getRegistryKey() + "@" + deadRegistry.getRegistryValue();
        long now = System.currentTimeMillis();
        if (isSuppressed(quietKey, now)) {
            logger.info(">>>>>>>>>>> datax-web executor offline alarm suppressed by quiet period ({}s), app={}, addr={}",
                    alarmProperties.getQuietPeriodSeconds(), deadRegistry.getRegistryKey(), deadRegistry.getRegistryValue());
            return AlarmOutcome.SUPPRESSED;
        }

        List<String> safeRemaining = remainingAddresses != null ? remainingAddresses : Collections.emptyList();
        boolean allSuccess = true;
        for (JobAlarm alarm : applicable) {
            try {
                boolean result = alarm.doExecutorOfflineAlarm(group, deadRegistry, safeRemaining);
                if (!result) {
                    allSuccess = false;
                }
            } catch (Exception e) {
                allSuccess = false;
                logger.error(">>>>>>>>>>> datax-web executor offline alarm channel [{}] error, app={}, addr={}",
                        alarm.getName(), deadRegistry.getRegistryKey(), deadRegistry.getRegistryValue(), e);
            }
        }

        if (allSuccess) {
            recordQuietTime(quietKey, now);
            return AlarmOutcome.SUCCESS;
        }
        return AlarmOutcome.FAIL;
    }

    public void clearQuietPeriodCache() {
        lastAlarmTimeMap.clear();
    }

    private boolean isSuppressed(String quietKey, long now) {
        long quietSeconds = alarmProperties.getQuietPeriodSeconds();
        if (quietSeconds <= 0) {
            return false;
        }
        Long lastSent = lastAlarmTimeMap.get(quietKey);
        return lastSent != null && (now - lastSent) < quietSeconds * 1000L;
    }

    private void recordQuietTime(String quietKey, long now) {
        long quietSeconds = alarmProperties.getQuietPeriodSeconds();
        if (quietSeconds <= 0) {
            return;
        }
        if (lastAlarmTimeMap.size() >= MAX_QUIET_CACHE_SIZE) {
            long expireBefore = now - quietSeconds * 1000L;
            for (Map.Entry<String, Long> entry : lastAlarmTimeMap.entrySet()) {
                if (entry.getValue() < expireBefore) {
                    lastAlarmTimeMap.remove(entry.getKey(), entry.getValue());
                }
            }
        }
        lastAlarmTimeMap.put(quietKey, now);
    }
}
