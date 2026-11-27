package com.wugui.admin.dao;

import com.wugui.datax.admin.DataXAdminApplication;
import com.wugui.datax.admin.entity.JobRegistry;
import com.wugui.datax.admin.mapper.JobRegistryMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.Date;
import java.util.List;

@Disabled("Requires external MySQL database")
@SpringBootTest(classes = DataXAdminApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class JobRegistryMapperTest {

    @Resource
    private JobRegistryMapper jobRegistryMapper;

    @Test
    public void test() {
        int ret = jobRegistryMapper.registryUpdate("g1", "k1", "v1", 0, 0, 0, new Date());
        if (ret < 1) {
            ret = jobRegistryMapper.registrySave("g1", "k1", "v1", 0, 0, 0, new Date());
        }

        List<JobRegistry> list = jobRegistryMapper.findAll(1, new Date());

        int ret2 = jobRegistryMapper.removeDead(Arrays.asList(1));
    }

}
