package com.wugui.datax.util;

import com.wugui.datatx.core.biz.impl.ExecutorBizImpl;
import com.wugui.datatx.core.biz.model.ReturnT;
import com.wugui.datatx.core.biz.model.TriggerParam;
import com.wugui.datatx.core.glue.GlueTypeEnum;
import com.wugui.datatx.core.util.ProcessUtil;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

public class ProcessUtilAndGlueSecurityTest {

    @Test
    public void testGlueExecutionDisabledByDefaultAndToggleable() {
        ExecutorBizImpl defaultBiz = new ExecutorBizImpl();
        Assertions.assertFalse(defaultBiz.isGlueEnabled());

        TriggerParam groovyParam = new TriggerParam();
        groovyParam.setJobId(9001);
        groovyParam.setGlueType(GlueTypeEnum.GLUE_GROOVY.name());
        groovyParam.setGlueSource("println 'hi'");
        ReturnT<String> groovyRes = defaultBiz.run(groovyParam);
        Assertions.assertEquals(ReturnT.FAIL_CODE, groovyRes.getCode());
        Assertions.assertTrue(groovyRes.getMsg().contains("disabled"));

        TriggerParam shellParam = new TriggerParam();
        shellParam.setJobId(9002);
        shellParam.setGlueType(GlueTypeEnum.GLUE_SHELL.name());
        shellParam.setGlueSource("#!/bin/bash\necho hi");
        ReturnT<String> shellRes = defaultBiz.run(shellParam);
        Assertions.assertEquals(ReturnT.FAIL_CODE, shellRes.getCode());
        Assertions.assertTrue(shellRes.getMsg().contains("disabled"));
    }

    @Test
    public void testProcessUtilRejectsInvalidPidsAndKillsChildProcess() throws Exception {
        Assertions.assertThrows(IllegalArgumentException.class, () -> ProcessUtil.killProcessByPid(null));
        Assertions.assertThrows(IllegalArgumentException.class, () -> ProcessUtil.killProcessByPid(""));
        Assertions.assertThrows(IllegalArgumentException.class, () -> ProcessUtil.killProcessByPid("-1"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> ProcessUtil.killProcessByPid("0"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> ProcessUtil.killProcessByPid("123 && whoami"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> ProcessUtil.killProcessByPid("abc"));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> ProcessUtil.killProcessByPid(String.valueOf(ProcessHandle.current().pid())));

        Process sleeper = new ProcessBuilder("sleep", "30").start();
        try {
            String pid = ProcessUtil.getProcessId(sleeper);
            Assertions.assertTrue(sleeper.isAlive());
            boolean killed = ProcessUtil.killProcessByPid(pid);
            Assertions.assertTrue(killed);
            Assertions.assertTrue(sleeper.waitFor(5, TimeUnit.SECONDS));
            Assertions.assertFalse(sleeper.isAlive());
        } finally {
            if (sleeper.isAlive()) {
                sleeper.destroyForcibly();
            }
        }
    }
}
