package com.wugui.datax.admin.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.wugui.datax.admin.entity.JobDatasource;
import com.wugui.datax.admin.mapper.JobDatasourceMapper;
import com.wugui.datax.admin.service.JobDatasourceService;
import com.wugui.datax.admin.tool.query.DatasourcePoolManager;
import com.wugui.datax.admin.util.AESUtil;
import com.wugui.datax.admin.util.JdbcConstants;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.Resource;
import java.io.IOException;
import java.util.List;

/**
 * Created by jingwk on 2020/01/30
 */
@Service
@Transactional(rollbackFor = Exception.class)
public class JobDatasourceServiceImpl extends ServiceImpl<JobDatasourceMapper, JobDatasource> implements JobDatasourceService {

    @Resource
    private JobDatasourceMapper datasourceMapper;

    @Resource
    private DatasourcePoolManager datasourcePoolManager;

    @Override
    @Transactional(readOnly = true)
    public Boolean dataSourceTest(JobDatasource jobDatasource) throws IOException {
        if (JdbcConstants.HBASE.equals(jobDatasource.getDatasource())) {
            throw new UnsupportedOperationException("HBase native client has been removed in lightweight build; use RDBMS/ClickHouse/MongoDB datasources.");
        }
        String userName = AESUtil.decrypt(jobDatasource.getJdbcUsername());
        //  判断账密是否为密文
        if (userName == null && jobDatasource.getJdbcUsername() != null) {
            jobDatasource.setJdbcUsername(AESUtil.encrypt(jobDatasource.getJdbcUsername()));
        }
        String pwd = AESUtil.decrypt(jobDatasource.getJdbcPassword());
        if (pwd == null && jobDatasource.getJdbcPassword() != null) {
            jobDatasource.setJdbcPassword(AESUtil.encrypt(jobDatasource.getJdbcPassword()));
        }
        if (JdbcConstants.MONGODB.equals(jobDatasource.getDatasource())) {
            return datasourcePoolManager.testMongoConnection(jobDatasource);
        }
        return datasourcePoolManager.testJdbcConnection(jobDatasource);
    }

    @Override
    public int update(JobDatasource datasource) {
        int rows = datasourceMapper.update(datasource);
        if (datasource != null) {
            datasourcePoolManager.evictDatasource(datasource.getId());
        }
        return rows;
    }

    @Override
    @Transactional(readOnly = true)
    public List<JobDatasource> selectAllDatasource() {
        return datasourceMapper.selectList(null);
    }

}