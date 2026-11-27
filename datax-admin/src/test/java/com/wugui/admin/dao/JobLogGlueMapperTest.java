package com.wugui.admin.dao;

import com.wugui.datax.admin.DataXAdminApplication;
import com.wugui.datax.admin.entity.JobLogGlue;
import com.wugui.datax.admin.mapper.JobLogGlueMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Date;
import java.util.List;

@Disabled("Requires external MySQL database")
@SpringBootTest(classes = DataXAdminApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class JobLogGlueMapperTest {

    @Resource
    private JobLogGlueMapper jobLogGlueMapper;

    @Test
    public void test() {
        JobLogGlue logGlue = new JobLogGlue();
        logGlue.setJobId(1);
        logGlue.setGlueType("1");
        logGlue.setGlueSource("1");
        logGlue.setGlueRemark("1");

        logGlue.setAddTime(new Date());
        logGlue.setUpdateTime(new Date());
        int ret = jobLogGlueMapper.save(logGlue);

        List<JobLogGlue> list = jobLogGlueMapper.findByJobId(1);

        int ret2 = jobLogGlueMapper.removeOld(1, 1);

        int ret3 = jobLogGlueMapper.deleteByJobId(1);
    }

}
