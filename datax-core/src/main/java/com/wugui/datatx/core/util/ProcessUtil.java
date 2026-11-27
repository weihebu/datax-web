package com.wugui.datatx.core.util;

import com.sun.jna.Platform;
import com.wugui.datatx.core.log.JobLogger;
import com.wugui.datatx.core.thread.JobThread;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * ProcessUtil
 *
 * @author jingwk
 * @version 1.0
 * @since 2019/11/09
 */

public class ProcessUtil {

    private static Logger logger = LoggerFactory.getLogger(JobThread.class);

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
     * 关闭Linux进程
     *
     * @param pid 进程的PID
     */
    public static boolean killProcessByPid(String pid) {
        if (StringUtils.isEmpty(pid) || "-1".equals(pid)) {
            throw new RuntimeException("Pid ==" + pid);
        }
        Process process = null;
        BufferedReader reader = null;
        boolean result;
        ProcessBuilder processBuilder;
        if (Platform.isWindows()) {
            processBuilder = new ProcessBuilder("cmd.exe", "/c", "taskkill", "/PID", pid, "/F", "/T");
        } else {
            processBuilder = new ProcessBuilder("kill", pid);
        }
        try {
            //杀掉进程
            process = processBuilder.start();
            reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                JobLogger.log(line);
            }
            result = true;
        } catch (Exception e) {
            logger.error("kill pid error", e);
            result = false;
        } finally {
            if (process != null) {
                process.destroy();
            }
            if (reader != null) {
                try {
                    reader.close();
                } catch (IOException e) {
                    logger.error("reader close error", e);
                }
            }
        }
        return result;
    }

}
