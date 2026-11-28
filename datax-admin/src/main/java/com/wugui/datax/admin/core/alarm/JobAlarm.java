package com.wugui.datax.admin.core.alarm;

import com.wugui.datax.admin.entity.JobGroup;
import com.wugui.datax.admin.entity.JobInfo;
import com.wugui.datax.admin.entity.JobLog;
import com.wugui.datax.admin.entity.JobRegistry;

import java.util.List;

/**
 * Pluggable alarm channel SPI.
 */
public interface JobAlarm {

    /**
     * Channel identifier for logging.
     */
    String getName();

    /**
     * Whether this channel is enabled, properly configured, and applicable to the given job failure.
     */
    boolean isJobAlarmApplicable(JobInfo info, JobLog jobLog);

    /**
     * Dispatch a job failure alarm.
     *
     * @return true if dispatched successfully
     */
    boolean doJobAlarm(JobInfo info, JobLog jobLog, JobGroup group, AlarmTypeEnum alarmType);

    /**
     * Whether this channel is enabled, properly configured, and applicable to executor offline alerts.
     */
    boolean isExecutorAlarmApplicable();

    /**
     * Dispatch an executor node offline alarm.
     *
     * @return true if dispatched successfully
     */
    boolean doExecutorOfflineAlarm(JobGroup group, JobRegistry deadRegistry, List<String> remainingAddresses);
}
