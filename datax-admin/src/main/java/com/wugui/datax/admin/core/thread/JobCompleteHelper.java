package com.wugui.datax.admin.core.thread;

import com.wugui.datatx.core.biz.ExecutorBiz;
import com.wugui.datatx.core.biz.model.ReturnT;
import com.wugui.datax.admin.core.conf.JobAdminConfig;
import com.wugui.datax.admin.core.scheduler.JobScheduler;
import com.wugui.datax.admin.core.util.I18nUtil;
import com.wugui.datax.admin.entity.JobGroup;
import com.wugui.datax.admin.entity.JobLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;

import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Lost-job monitor: detects running jobs whose executor is no longer online and marks them failed
 * so JobFailMonitorHelper can retry and alert.
 */
public class JobCompleteHelper {

    private static final Logger logger = LoggerFactory.getLogger(JobCompleteHelper.class);

    private static final JobCompleteHelper instance = new JobCompleteHelper();

    public static JobCompleteHelper getInstance() {
        return instance;
    }

    private Thread monitorThread;
    private volatile boolean toStop = false;

    public void start() {
        toStop = false;
        monitorThread = new Thread(() -> {
            // Delay initial run slightly so executors have time to register after admin startup
            try {
                TimeUnit.SECONDS.sleep(50);
            } catch (InterruptedException e) {
                if (!toStop) {
                    logger.error(e.getMessage(), e);
                }
            }

            while (!toStop) {
                try {
                    checkLostJobsOnce();
                } catch (Exception e) {
                    if (!toStop) {
                        logger.error(">>>>>>>>>>> datax-web, job lost monitor thread error", e);
                    }
                }

                try {
                    TimeUnit.SECONDS.sleep(60);
                } catch (InterruptedException e) {
                    if (!toStop) {
                        logger.error(e.getMessage(), e);
                    }
                }
            }

            logger.info(">>>>>>>>>>> datax-web, job lost monitor thread stop");
        });
        monitorThread.setDaemon(true);
        monitorThread.setName("datax-web, admin JobCompleteHelper");
        monitorThread.start();
    }

    /**
     * Execute one lost-job scan cycle.
     */
    public void checkLostJobsOnce() {
        JobAdminConfig adminConfig = JobAdminConfig.getAdminConfig();
        if (adminConfig == null) {
            return;
        }
        int lostThresholdMinutes = adminConfig.getLostThresholdMinutes();
        if (lostThresholdMinutes <= 0) {
            return;
        }

        Date losedTime = new Date(System.currentTimeMillis() - lostThresholdMinutes * 60L * 1000L);
        List<Long> lostJobIds = adminConfig.getJobLogMapper().findLostJobIds(losedTime, 1000);
        if (lostJobIds == null || lostJobIds.isEmpty()) {
            return;
        }

        for (Long logId : lostJobIds) {
            JobLog log = adminConfig.getJobLogMapper().load(logId);
            if (log == null || log.getHandleCode() != 0) {
                continue;
            }

            // Protect long-running jobs on manually registered executors (addressType == 1)
            // which may not send heartbeats to job_registry.
            JobGroup group = adminConfig.getJobGroupMapper().load(log.getJobGroup());
            if (group != null && group.getAddressType() == 1 && StringUtils.hasText(log.getExecutorAddress())) {
                if (isManualExecutorStillRunningJob(log.getExecutorAddress(), log.getJobId())) {
                    logger.debug(">>>>>>>>>>> datax-web, manual executor still running job, skip lost mark. logId={}, addr={}",
                            log.getId(), log.getExecutorAddress());
                    continue;
                }
            }

            String lostMsg = null;
            try {
                lostMsg = I18nUtil.getString("joblog_lost_fail");
            } catch (Exception ignored) {
                // fallback below
            }
            if (!StringUtils.hasText(lostMsg)) {
                lostMsg = "任务结果丢失，标记失败";
            }

            JobLog updateLog = new JobLog();
            updateLog.setId(log.getId());
            updateLog.setHandleTime(new Date());
            updateLog.setHandleCode(ReturnT.FAIL_CODE);
            updateLog.setHandleMsg(lostMsg);

            int updated = adminConfig.getJobLogMapper().updateLostHandleInfo(updateLog);
            if (updated > 0) {
                adminConfig.getJobInfoMapper().updateLastHandleCode(log.getJobId(), ReturnT.FAIL_CODE);
                logger.warn(">>>>>>>>>>> datax-web, job result lost and marked as failed. logId={}, jobId={}, executorAddress={}",
                        log.getId(), log.getJobId(), log.getExecutorAddress());
            }
        }
    }

    private boolean isManualExecutorStillRunningJob(String executorAddress, int jobId) {
        try {
            ExecutorBiz executorBiz = JobScheduler.getExecutorBiz(executorAddress);
            if (executorBiz == null) {
                return false;
            }
            ReturnT<String> idleBeatResult = executorBiz.idleBeat(jobId);
            // idleBeat returns FAIL_CODE when the job thread is still running or queued
            return idleBeatResult != null && idleBeatResult.getCode() == ReturnT.FAIL_CODE;
        } catch (Exception e) {
            logger.debug(">>>>>>>>>>> datax-web, manual executor idleBeat probe failed for addr={}, jobId={}: {}",
                    executorAddress, jobId, e.getMessage());
            return false;
        }
    }

    public void toStop() {
        toStop = true;
        if (monitorThread == null) {
            return;
        }
        monitorThread.interrupt();
        try {
            monitorThread.join();
        } catch (InterruptedException e) {
            logger.error(e.getMessage(), e);
        }
    }
}
