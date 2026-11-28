package com.wugui.datax.admin.core.conf;

import com.wugui.datax.admin.core.alarm.AlarmProperties;
import com.wugui.datax.admin.core.alarm.JobAlarmer;
import com.wugui.datax.admin.core.scheduler.JobScheduler;
import com.wugui.datax.admin.mapper.*;
import com.wugui.datax.admin.util.AESUtil;
import com.wugui.datax.admin.util.JwtTokenUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import javax.sql.DataSource;

/**
 * xxl-job config
 *
 * @author xuxueli 2017-04-28
 */

@Component
public class JobAdminConfig implements InitializingBean, DisposableBean {

    private static final Logger logger = LoggerFactory.getLogger(JobAdminConfig.class);

    private static JobAdminConfig adminConfig = null;

    public static JobAdminConfig getAdminConfig() {
        return adminConfig;
    }


    // ---------------------- XxlJobScheduler ----------------------

    private JobScheduler xxlJobScheduler;

    @Override
    public void afterPropertiesSet() throws Exception {
        adminConfig = this;

        JwtTokenUtils.configure(jwtSecret, jwtExpirationSeconds);
        logSecurityWarnings();

        xxlJobScheduler = new JobScheduler();
        xxlJobScheduler.init();
    }

    private void logSecurityWarnings() {
        if (JwtTokenUtils.isUsingDefaultSecret()) {
            logger.warn(">>>>>>>>>>> [SECURITY WARNING] datax.security.jwt.secret is using the default value! Set a strong JWT_SECRET in env.properties or environment variables in production.");
        }
        if (accessToken == null || accessToken.trim().isEmpty()) {
            logger.warn(">>>>>>>>>>> [SECURITY WARNING] datax.job.accessToken is empty! Configure DATAX_ACCESS_TOKEN on both datax-admin and datax-executor in production.");
        }
        if (dataSourceAESKey == null || dataSourceAESKey.trim().isEmpty() || AESUtil.DEFAULT_AES_KEY.equals(dataSourceAESKey.trim())) {
            logger.warn(">>>>>>>>>>> [SECURITY WARNING] datasource.aes.key is using the default value! Set DATASOURCE_AES_KEY in env.properties or environment variables for new deployments.");
        }
    }

    @Override
    public void destroy() throws Exception {
        xxlJobScheduler.destroy();
    }


    // ---------------------- XxlJobScheduler ----------------------

    // conf
    @Value("${datax.job.i18n:}")
    private String i18n;

    @Value("${datax.job.accessToken:}")
    private String accessToken;

    @Value("${spring.mail.username:}")
    private String emailUserName;

    @Value("${datax.job.triggerpool.fast.max:200}")
    private int triggerPoolFastMax;

    @Value("${datax.job.triggerpool.slow.max:100}")
    private int triggerPoolSlowMax;

    @Value("${datax.job.logretentiondays:30}")
    private int logretentiondays;

    @Value("${datax.job.lost-threshold-minutes:10}")
    private int lostThresholdMinutes;

    @Value("${datasource.aes.key:AD42F6697B035B75}")
    private String dataSourceAESKey;

    @Value("${datax.security.jwt.secret:datax_admin}")
    private String jwtSecret;

    @Value("${datax.security.jwt.expiration-seconds:86400}")
    private long jwtExpirationSeconds;

    // dao, service

    @Resource
    private JobLogMapper jobLogMapper;
    @Resource
    private JobInfoMapper jobInfoMapper;
    @Resource
    private JobRegistryMapper jobRegistryMapper;
    @Resource
    private JobGroupMapper jobGroupMapper;
    @Resource
    private JobLogReportMapper jobLogReportMapper;
    @Autowired(required = false)
    private JavaMailSender mailSender;
    @Resource
    private DataSource dataSource;
    @Resource
    private JobDatasourceMapper jobDatasourceMapper;
    @Resource
    private JobAlarmer jobAlarmer;
    @Resource
    private AlarmProperties alarmProperties;

    public String getI18n() {
        return i18n;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public String getEmailUserName() {
        return emailUserName;
    }

    public int getTriggerPoolFastMax() {
        return triggerPoolFastMax < 200 ? 200 : triggerPoolFastMax;
    }

    public int getTriggerPoolSlowMax() {
        return triggerPoolSlowMax < 100 ? 100 : triggerPoolSlowMax;
    }

    public int getLogretentiondays() {
        return logretentiondays < 7 ? -1 : logretentiondays;
    }

    public int getLostThresholdMinutes() {
        return lostThresholdMinutes;
    }

    public JobLogMapper getJobLogMapper() {
        return jobLogMapper;
    }

    public JobInfoMapper getJobInfoMapper() {
        return jobInfoMapper;
    }

    public JobRegistryMapper getJobRegistryMapper() {
        return jobRegistryMapper;
    }

    public JobGroupMapper getJobGroupMapper() {
        return jobGroupMapper;
    }

    public JobLogReportMapper getJobLogReportMapper() {
        return jobLogReportMapper;
    }

    public JavaMailSender getMailSender() {
        return mailSender;
    }

    public DataSource getDataSource() {
        return dataSource;
    }

    public JobDatasourceMapper getJobDatasourceMapper() {
        return jobDatasourceMapper;
    }

    public JobAlarmer getJobAlarmer() {
        return jobAlarmer;
    }

    public AlarmProperties getAlarmProperties() {
        return alarmProperties;
    }

    public String getDataSourceAESKey() {
        return dataSourceAESKey;
    }

    public void setDataSourceAESKey(String dataSourceAESKey) {
        this.dataSourceAESKey = dataSourceAESKey;
    }
}
