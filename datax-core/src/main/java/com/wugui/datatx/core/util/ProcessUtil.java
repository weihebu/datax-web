package com.wugui.datatx.core.util;

import com.wugui.datatx.core.log.JobLogger;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * ProcessUtil
 *
 * @author jingwk
 * @version 1.0
 * @since 2019/11/09
 */
public class ProcessUtil {

    private static final Logger logger = LoggerFactory.getLogger(ProcessUtil.class);
    private static final Pattern POSITIVE_PID_PATTERN = Pattern.compile("^[1-9]\\d{0,9}$");

    public static String getProcessId(Process process) {
        if (process == null) {
            return "-1";
        }
        try {
            return String.valueOf(process.pid());
        } catch (UnsupportedOperationException e) {
            logger.error("get process id error", e);
            return "-1";
        }
    }

    /**
     * 安全终止指定 PID 及其所有子进程树（兼容 Linux / Windows，消除 shell 命令拼接与孤儿进程残留）
     *
     * @param pid 进程的正整数 PID
     */
    public static boolean killProcessByPid(String pid) {
        if (StringUtils.isBlank(pid) || !POSITIVE_PID_PATTERN.matcher(pid.trim()).matches()) {
            throw new IllegalArgumentException("Invalid process id: " + pid);
        }
        long targetPid = Long.parseLong(pid.trim());
        long currentPid = ProcessHandle.current().pid();
        if (targetPid == currentPid) {
            throw new IllegalArgumentException("Refusing to terminate current executor JVM process: " + targetPid);
        }

        Optional<ProcessHandle> optionalHandle = ProcessHandle.of(targetPid);
        if (optionalHandle.isEmpty()) {
            JobLogger.log("Process {} already exited.", targetPid);
            return true;
        }

        ProcessHandle rootHandle = optionalHandle.get();
        List<ProcessHandle> descendants = rootHandle.descendants().collect(Collectors.toList());

        // 1. Graceful termination (children first, then root)
        for (int i = descendants.size() - 1; i >= 0; i--) {
            descendants.get(i).destroy();
        }
        rootHandle.destroy();

        try {
            rootHandle.onExit().get(3, TimeUnit.SECONDS);
        } catch (Exception ignored) {
            // Fall through to forcible destroy
        }

        // 2. Forcible termination for any remaining alive processes in the tree
        for (int i = descendants.size() - 1; i >= 0; i--) {
            ProcessHandle child = descendants.get(i);
            if (child.isAlive()) {
                child.destroyForcibly();
            }
        }
        if (rootHandle.isAlive()) {
            rootHandle.destroyForcibly();
            try {
                rootHandle.onExit().get(2, TimeUnit.SECONDS);
            } catch (Exception ignored) {
                // ignore wait timeout
            }
        }

        boolean terminated = !rootHandle.isAlive();
        JobLogger.log("Terminate process tree pid={} (descendants={}), result={}", targetPid, descendants.size(), terminated);
        return terminated;
    }

    /**
     * Helper to forcefully terminate a Java Process and all its descendants.
     */
    public static void destroyProcessTree(Process process) {
        if (process == null) {
            return;
        }
        try {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
        } catch (Exception e) {
            logger.debug("Error destroying descendant processes", e);
        }
        process.destroyForcibly();
    }
}
