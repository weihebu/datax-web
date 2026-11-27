package com.wugui.datax.executor.test;

import com.wugui.datax.executor.DataXExecutorApplication;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

@SpringBootTest(
        classes = DataXExecutorApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "datax.job.admin.addresses=",
                "datax.job.executor.port=29999",
                "datax.job.executor.logpath=${java.io.tmpdir}/datax-executor-boot-test"
        }
)
public class DataXExecutorExampleBootApplicationTests {

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    public void contextLoads() {
        Assertions.assertNotNull(applicationContext);
    }

}