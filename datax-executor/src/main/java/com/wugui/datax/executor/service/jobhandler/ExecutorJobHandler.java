package com.wugui.datax.executor.service.jobhandler;

import com.wugui.datatx.core.biz.model.HandleProcessCallbackParam;
import com.wugui.datatx.core.biz.model.ReturnT;
import com.wugui.datatx.core.biz.model.TriggerParam;
import com.wugui.datatx.core.handler.IJobHandler;
import com.wugui.datatx.core.handler.annotation.JobHandler;
import com.wugui.datatx.core.log.JobLogger;
import com.wugui.datatx.core.thread.ProcessCallbackThread;
import com.wugui.datatx.core.util.ProcessUtil;
import com.wugui.datax.executor.service.logparse.LogStatistics;
import com.wugui.datax.executor.util.SystemUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.UUID;
import java.util.concurrent.FutureTask;

import static com.wugui.datax.executor.service.command.BuildCommand.buildDataXExecutorCmd;
import static com.wugui.datax.executor.service.jobhandler.DataXConstant.DEFAULT_JSON;
import static com.wugui.datax.executor.service.logparse.AnalysisStatistics.analysisStatisticsLog;

/**
 * DataX任务运行
 *
 * @author jingwk 2019-11-16
 */

@JobHandler(value = "executorJobHandler")
@Component
public class ExecutorJobHandler extends IJobHandler {

    @Value("${datax.executor.jsonpath:./data/applogs/executor/json}")
    private String jsonPath;

    @Value("${datax.pypath:datax.py}")
    private String dataXPyPath;

    @Value("${datax.executor.python-bin:}")
    private String pythonBin;

    @Override
    public ReturnT<String> execute(TriggerParam trigger) {

        int exitValue = -1;
        Thread futureThread = null;
        Thread errThread = null;
        String prcsId = null;
        Process process = null;
        String tmpFilePath = generateTemJsonFile(trigger.getJobJson());
        LogStatistics logStatistics = null;

        try {
            String[] cmdarrayFinal = buildDataXExecutorCmd(trigger, tmpFilePath, dataXPyPath, pythonBin);
            process = new ProcessBuilder(cmdarrayFinal).start();
            prcsId = ProcessUtil.getProcessId(process);
            JobLogger.log("------------------DataX process id: " + prcsId);
            jobTmpFiles.put(prcsId, tmpFilePath);
            // update datax process id
            HandleProcessCallbackParam prcs = new HandleProcessCallbackParam(trigger.getLogId(), trigger.getLogDateTime(), prcsId);
            ProcessCallbackThread.pushCallBack(prcs);

            // Start BOTH stdout and stderr reader threads concurrently to prevent OS pipe buffer deadlocks
            final Process runningProcess = process;
            FutureTask<LogStatistics> futureTask = new FutureTask<>(() -> analysisStatisticsLog(new BufferedInputStream(runningProcess.getInputStream())));
            futureThread = new Thread(futureTask, "datax-stdout-" + prcsId);
            errThread = new Thread(() -> {
                try {
                    analysisStatisticsLog(new BufferedInputStream(runningProcess.getErrorStream()));
                } catch (IOException e) {
                    JobLogger.log(e);
                }
            }, "datax-stderr-" + prcsId);

            futureThread.start();
            errThread.start();

            logStatistics = futureTask.get();
            exitValue = process.waitFor(); // exit code: 0=success, 1=error
            errThread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            ProcessUtil.destroyProcessTree(process);
            JobLogger.log(e);
        } catch (Exception e) {
            ProcessUtil.destroyProcessTree(process);
            JobLogger.log(e);
        } finally {
            if (futureThread != null && futureThread.isAlive()) {
                futureThread.interrupt();
            }
            if (errThread != null && errThread.isAlive()) {
                errThread.interrupt();
            }
            if (prcsId != null) {
                jobTmpFiles.remove(prcsId);
            }
            // 删除临时文件
            if (tmpFilePath != null) {
                try {
                    Files.deleteIfExists(Path.of(tmpFilePath));
                } catch (IOException e) {
                    JobLogger.log("JSON 临时文件删除异常：" + e.getMessage());
                }
            }
        }
        if (exitValue == 0) {
            return new ReturnT<>(200, logStatistics != null ? logStatistics.toString() : "");
        } else {
            return new ReturnT<>(IJobHandler.FAIL.getCode(), "command exit value(" + exitValue + ") is failed");
        }
    }

    /**
     * Write job JSON to a local temporary file without mutating shared bean state and with owner-only POSIX permissions.
     */
    String generateTemJsonFile(String jobJson) {
        String effectiveJsonPath = this.jsonPath;
        String dataXHomePath = SystemUtils.getDataXHomePath();
        if (StringUtils.isNotEmpty(dataXHomePath)) {
            effectiveJsonPath = dataXHomePath + DEFAULT_JSON;
        }
        if (StringUtils.isBlank(effectiveJsonPath)) {
            effectiveJsonPath = "./data/applogs/executor/json";
        }
        Path dir = Path.of(effectiveJsonPath);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            JobLogger.log("JSON 临时目录创建异常：" + e.getMessage());
        }
        Path tmpFile = dir.resolve("jobTmp-" + UUID.randomUUID().toString().replace("-", "") + ".conf");
        try {
            Files.writeString(tmpFile, jobJson != null ? jobJson : "", StandardCharsets.UTF_8);
            try {
                Files.setPosixFilePermissions(tmpFile, PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException ignored) {
                // Non-POSIX filesystem (e.g. Windows)
            }
        } catch (IOException e) {
            JobLogger.log("JSON 临时文件写入异常：" + e.getMessage());
        }
        return tmpFile.toString();
    }

}
