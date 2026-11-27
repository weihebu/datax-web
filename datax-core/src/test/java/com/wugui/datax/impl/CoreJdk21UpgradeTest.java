package com.wugui.datax.impl;

import com.wugui.datatx.core.biz.model.ReturnT;
import com.wugui.datatx.core.biz.model.TriggerParam;
import com.wugui.datatx.core.glue.GlueFactory;
import com.wugui.datatx.core.handler.IJobHandler;
import com.wugui.datatx.core.util.OSUtils;
import com.wugui.datatx.core.util.ProcessUtil;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class CoreJdk21UpgradeTest {

    @Test
    public void testProcessUtilPidOnJdk21() throws Exception {
        Process process = new ProcessBuilder("echo", "jdk21-ok").start();
        try {
            String pid = ProcessUtil.getProcessId(process);
            Assertions.assertNotNull(pid);
            Assertions.assertNotEquals("-1", pid);
            Assertions.assertTrue(Long.parseLong(pid) > 0);
        } finally {
            process.waitFor();
        }
    }

    @Test
    public void testOSUtilsMetricsWithOshi6() {
        Assertions.assertTrue(OSUtils.totalMemorySize() > 0);
        Assertions.assertTrue(OSUtils.memoryUsage() >= 0);
        Assertions.assertTrue(OSUtils.loadAverage() >= 0);
        Assertions.assertTrue(OSUtils.cpuUsage() >= 0);
    }

    @Test
    public void testGroovy5GlueFactoryOnJdk21() throws Exception {
        String groovyCode = """
                package com.wugui.datatx.service.handler
                import com.wugui.datatx.core.biz.model.ReturnT
                import com.wugui.datatx.core.biz.model.TriggerParam
                import com.wugui.datatx.core.handler.IJobHandler
                class DemoGlueJobHandler extends IJobHandler {
                    @Override
                    ReturnT<String> execute(TriggerParam tgParam) throws Exception {
                        return new ReturnT<String>(200, "groovy5-jdk21-ok")
                    }
                }
                """;
        IJobHandler handler = GlueFactory.getInstance().loadNewInstance(groovyCode);
        Assertions.assertNotNull(handler);
        ReturnT<String> res = handler.execute(new TriggerParam());
        Assertions.assertEquals(200, res.getCode());
        Assertions.assertEquals("groovy5-jdk21-ok", res.getMsg());
    }
}
