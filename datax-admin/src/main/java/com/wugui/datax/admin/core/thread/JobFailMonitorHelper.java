package com.wugui.datax.admin.core.thread;

import com.wugui.datax.admin.core.alarm.AlarmProperties;
import com.wugui.datax.admin.core.alarm.JobAlarmer;
import com.wugui.datax.admin.core.conf.JobAdminConfig;
import com.wugui.datax.admin.core.trigger.TriggerTypeEnum;
import com.wugui.datax.admin.core.util.I18nUtil;
import com.wugui.datax.admin.entity.JobInfo;
import com.wugui.datax.admin.entity.JobLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * job monitor instance
 *
 * @author xuxueli 2015-9-1 18:05:56
 */
public class JobFailMonitorHelper {
	private static Logger logger = LoggerFactory.getLogger(JobFailMonitorHelper.class);

	private static final long RETRY_LOOKBACK_MS = TimeUnit.HOURS.toMillis(1);
	private static final long RETRY_STATE_TTL_MS = TimeUnit.HOURS.toMillis(2);

	private static JobFailMonitorHelper instance = new JobFailMonitorHelper();
	public static JobFailMonitorHelper getInstance(){
		return instance;
	}

	private static class AlarmRetryState {
		final int attempts;
		final long nextRetryAt;
		final long updatedAt;

		AlarmRetryState(int attempts, long nextRetryAt, long updatedAt) {
			this.attempts = attempts;
			this.nextRetryAt = nextRetryAt;
			this.updatedAt = updatedAt;
		}
	}

	private final ConcurrentHashMap<Long, AlarmRetryState> alarmRetryStateMap = new ConcurrentHashMap<>();

	// ---------------------- monitor ----------------------

	private Thread monitorThread;
	private volatile boolean toStop = false;
	public void start(){
		toStop = false;
		monitorThread = new Thread(new Runnable() {

			@Override
			public void run() {

				// monitor
				while (!toStop) {
					try {
						processOnce();
					} catch (Exception e) {
						if (!toStop) {
							logger.error(">>>>>>>>>>> datax-web, job fail monitor thread error", e);
						}
					}

                    try {
                        TimeUnit.SECONDS.sleep(10);
                    } catch (Exception e) {
                        if (!toStop) {
                            logger.error(e.getMessage(), e);
                        }
                    }

                }

				logger.info(">>>>>>>>>>> datax-web, job fail monitor thread stop");

			}
		});
		monitorThread.setDaemon(true);
		monitorThread.setName("datax-web, admin JobFailMonitorHelper");
		monitorThread.start();
	}

	/**
	 * Execute one fail-monitor and alarm-retry cycle.
	 */
	public void processOnce() {
		JobAdminConfig adminConfig = JobAdminConfig.getAdminConfig();
		if (adminConfig == null) {
			return;
		}
		processNewFailures(adminConfig);
		processFailedAlarmRetries(adminConfig);
	}

	private void processNewFailures(JobAdminConfig adminConfig) {
		List<Long> failLogIds = adminConfig.getJobLogMapper().findFailJobLogIds(1000);
		if (failLogIds == null || failLogIds.isEmpty()) {
			return;
		}
		AlarmProperties alarmProperties = adminConfig.getAlarmProperties();
		for (long failLogId : failLogIds) {
			// lock log
			int lockRet = adminConfig.getJobLogMapper().updateAlarmStatus(failLogId, 0, -1);
			if (lockRet < 1) {
				continue;
			}
			JobLog log = adminConfig.getJobLogMapper().load(failLogId);
			if (log == null) {
				continue;
			}
			JobInfo info = adminConfig.getJobInfoMapper().loadById(log.getJobId());

			// 1、fail retry monitor (runs regardless of alarm switch)
			boolean triggeredJobRetry = false;
			if (log.getExecutorFailRetryCount() > 0) {
				JobTriggerPoolHelper.trigger(log.getJobId(), TriggerTypeEnum.RETRY, (log.getExecutorFailRetryCount() - 1), log.getExecutorShardingParam(), log.getExecutorParam());
				String retryMsg = "<br><br><span style=\"color:#F39C12;\" > >>>>>>>>>>>" + I18nUtil.getString("jobconf_trigger_type_retry") + "<<<<<<<<<<< </span><br>";
				log.setTriggerMsg((log.getTriggerMsg() != null ? log.getTriggerMsg() : "") + retryMsg);
				adminConfig.getJobLogMapper().updateTriggerInfo(log);
				triggeredJobRetry = true;
			}

			// 2、fail alarm monitor
			// 告警状态：0-默认、-1=锁定状态、1-无需告警、2-告警成功、3-告警失败
			int newAlarmStatus;
			if (triggeredJobRetry && alarmProperties.isOnlyAfterRetryExhausted()) {
				logger.debug(">>>>>>>>>>> datax-web skip intermediate retry alarm, jobId={}, jobLogId={}, remainingRetry={}",
						log.getJobId(), failLogId, log.getExecutorFailRetryCount() - 1);
				newAlarmStatus = 1;
			} else {
				JobAlarmer.AlarmOutcome outcome = adminConfig.getJobAlarmer().alarmJobFail(info, log, false);
				newAlarmStatus = toAlarmStatus(outcome);
				if (newAlarmStatus == 3 && alarmProperties.isEnabled() && alarmProperties.getFailRetryMax() > 0) {
					long now = System.currentTimeMillis();
					long delayMs = Math.max(1L, alarmProperties.getFailRetryIntervalSeconds()) * 1000L;
					alarmRetryStateMap.put(failLogId, new AlarmRetryState(0, now + delayMs, now));
				}
			}

			adminConfig.getJobLogMapper().updateAlarmStatus(failLogId, -1, newAlarmStatus);
		}
	}

	private void processFailedAlarmRetries(JobAdminConfig adminConfig) {
		AlarmProperties alarmProperties = adminConfig.getAlarmProperties();
		if (alarmProperties == null || !alarmProperties.isEnabled() || alarmProperties.getFailRetryMax() <= 0) {
			return;
		}

		long now = System.currentTimeMillis();
		cleanupStaleRetryStates(now);

		Date minTriggerTime = new Date(now - RETRY_LOOKBACK_MS);
		List<Long> retryLogIds = adminConfig.getJobLogMapper().findFailAlarmRetryLogIds(minTriggerTime, 200);
		if (retryLogIds == null || retryLogIds.isEmpty()) {
			return;
		}

		int maxRetries = alarmProperties.getFailRetryMax();
		long baseIntervalSec = Math.max(1L, alarmProperties.getFailRetryIntervalSeconds());

		for (long logId : retryLogIds) {
			AlarmRetryState state = alarmRetryStateMap.get(logId);
			if (state == null) {
				state = new AlarmRetryState(0, now, now);
			}
			if (state.attempts >= maxRetries) {
				continue;
			}
			if (now < state.nextRetryAt) {
				continue;
			}

			int lockRet = adminConfig.getJobLogMapper().updateAlarmStatus(logId, 3, -1);
			if (lockRet < 1) {
				continue;
			}

			JobLog log = adminConfig.getJobLogMapper().load(logId);
			if (log == null) {
				alarmRetryStateMap.remove(logId);
				continue;
			}
			JobInfo info = adminConfig.getJobInfoMapper().loadById(log.getJobId());

			// Retry alarm dispatch only; never re-trigger DataX job execution here
			JobAlarmer.AlarmOutcome outcome = adminConfig.getJobAlarmer().alarmJobFail(info, log, true);
			int newAlarmStatus = toAlarmStatus(outcome);
			if (newAlarmStatus == 3) {
				int nextAttempts = state.attempts + 1;
				long backoffMs = baseIntervalSec * (1L << Math.min(nextAttempts, 6)) * 1000L;
				alarmRetryStateMap.put(logId, new AlarmRetryState(nextAttempts, now + backoffMs, now));
				logger.warn(">>>>>>>>>>> datax-web, alarm retry {}/{} failed, jobLogId={}", nextAttempts, maxRetries, logId);
			} else {
				alarmRetryStateMap.remove(logId);
				logger.info(">>>>>>>>>>> datax-web, alarm retry succeeded, jobLogId={}, status={}", logId, newAlarmStatus);
			}

			adminConfig.getJobLogMapper().updateAlarmStatus(logId, -1, newAlarmStatus);
		}
	}

	private int toAlarmStatus(JobAlarmer.AlarmOutcome outcome) {
		if (outcome == JobAlarmer.AlarmOutcome.SUCCESS) {
			return 2;
		}
		if (outcome == JobAlarmer.AlarmOutcome.FAIL) {
			return 3;
		}
		return 1;
	}

	private void cleanupStaleRetryStates(long now) {
		if (alarmRetryStateMap.isEmpty()) {
			return;
		}
		for (Map.Entry<Long, AlarmRetryState> entry : alarmRetryStateMap.entrySet()) {
			if (now - entry.getValue().updatedAt > RETRY_STATE_TTL_MS) {
				alarmRetryStateMap.remove(entry.getKey(), entry.getValue());
			}
		}
	}

	public void clearRetryState() {
		alarmRetryStateMap.clear();
	}

	public void toStop(){
		toStop = true;
		if (monitorThread == null) {
			return;
		}
		// interrupt and wait
		monitorThread.interrupt();
		try {
			monitorThread.join();
		} catch (InterruptedException e) {
			logger.error(e.getMessage(), e);
		}
	}

}
