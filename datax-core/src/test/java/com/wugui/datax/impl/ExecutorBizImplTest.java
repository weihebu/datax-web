package com.wugui.datax.impl;

import com.wugui.datatx.core.biz.ExecutorBiz;
import com.wugui.datatx.core.biz.model.LogResult;
import com.wugui.datatx.core.biz.model.ReturnT;
import com.wugui.datatx.core.biz.model.TriggerParam;
import com.wugui.datatx.core.enums.ExecutorBlockStrategyEnum;
import com.wugui.datatx.core.executor.JobExecutor;
import com.wugui.datatx.core.glue.GlueTypeEnum;
import com.wugui.datax.rpc.remoting.invoker.call.CallType;
import com.wugui.datax.rpc.remoting.invoker.reference.XxlRpcReferenceBean;
import com.wugui.datax.rpc.remoting.invoker.route.LoadBalance;
import com.wugui.datax.rpc.remoting.net.impl.netty_http.client.NettyHttpClient;
import com.wugui.datax.rpc.serialize.impl.JacksonSerializer;
import com.wugui.datax.rpc.util.NetUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

public class ExecutorBizImplTest {

    public JobExecutor jobExecutor = null;
    public ExecutorBiz executorBiz = null;

    @BeforeEach
    public void before() throws Exception {
        int port = NetUtil.findAvailablePort(19999);
        Path tempLogDir = Files.createTempDirectory("datax-executor-test-");

        // init executor
        jobExecutor = new JobExecutor();
        jobExecutor.setAdminAddresses(null);
        jobExecutor.setAppName("datax-executor");
        jobExecutor.setIp("127.0.0.1");
        jobExecutor.setPort(port);
        jobExecutor.setAccessToken(null);
        jobExecutor.setLogPath(tempLogDir.toString());
        jobExecutor.setLogRetentionDays(-1);

        // start executor
        jobExecutor.start();

        TimeUnit.MILLISECONDS.sleep(500);

        // init executor biz proxy
        XxlRpcReferenceBean referenceBean = new XxlRpcReferenceBean();
        referenceBean.setClient(NettyHttpClient.class);
        referenceBean.setSerializer(JacksonSerializer.class);
        referenceBean.setCallType(CallType.SYNC);
        referenceBean.setLoadBalance(LoadBalance.ROUND);
        referenceBean.setIface(ExecutorBiz.class);
        referenceBean.setVersion(null);
        referenceBean.setTimeout(3000);
        referenceBean.setAddress("127.0.0.1:" + port);
        referenceBean.setAccessToken(null);
        referenceBean.setInvokeCallback(null);
        referenceBean.setInvokerFactory(null);

        executorBiz = (ExecutorBiz) referenceBean.getObject();
    }

    @AfterEach
    public void after() {
        if (jobExecutor != null) {
            jobExecutor.destroy();
        }
    }

    @Test
    public void beatAndRpcOperations() {
        final ReturnT<String> beatRet = executorBiz.beat();
        Assertions.assertNotNull(beatRet);
        Assertions.assertEquals(200, beatRet.getCode());

        final ReturnT<String> idleRet = executorBiz.idleBeat(0);
        Assertions.assertNotNull(idleRet);
        Assertions.assertEquals(200, idleRet.getCode());

        final ReturnT<String> killRet = executorBiz.kill(0);
        Assertions.assertNotNull(killRet);
        Assertions.assertEquals(200, killRet.getCode());

        final ReturnT<LogResult> logRet = executorBiz.log(0L, 0, 0);
        Assertions.assertNotNull(logRet);
        Assertions.assertNotNull(logRet.getContent());
        Assertions.assertInstanceOf(LogResult.class, logRet.getContent());

        final TriggerParam triggerParam = new TriggerParam();
        triggerParam.setJobId(1);
        triggerParam.setExecutorHandler("demoJobHandler");
        triggerParam.setExecutorParams(null);
        triggerParam.setExecutorBlockStrategy(ExecutorBlockStrategyEnum.COVER_EARLY.name());
        triggerParam.setGlueType(GlueTypeEnum.BEAN.name());
        triggerParam.setGlueSource(null);
        triggerParam.setGlueUpdatetime(System.currentTimeMillis());
        triggerParam.setLogId(1);
        triggerParam.setLogDateTime(System.currentTimeMillis());

        final ReturnT<String> runRet = executorBiz.run(triggerParam);
        Assertions.assertNotNull(runRet);
    }

}
