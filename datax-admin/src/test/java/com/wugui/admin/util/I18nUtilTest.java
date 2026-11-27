package com.wugui.admin.util;

import com.wugui.datax.admin.DataXAdminApplication;
import com.wugui.datax.admin.core.util.I18nUtil;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * i18n util test
 *
 * @author xuxueli 2017-12-22 17:16:23
 */
@ActiveProfiles("test")
@SpringBootTest(classes = DataXAdminApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class I18nUtilTest {

    @Test
    public void test() {
        String adminName = I18nUtil.getString("admin_name");
        Assertions.assertNotNull(adminName);
        Assertions.assertNotNull(I18nUtil.getMultString("admin_name", "admin_name_full"));
        Assertions.assertNotNull(I18nUtil.getMultString());
    }

}
