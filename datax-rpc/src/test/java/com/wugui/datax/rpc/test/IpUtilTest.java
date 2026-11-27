package com.wugui.datax.rpc.test;

import com.wugui.datax.rpc.util.IpUtil;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * @author xuxueli 2018-10-23
 */
public class IpUtilTest {

    @Test
    public void testGetIpAndIpPort() {
        String ip = IpUtil.getIp();
        String ipPort = IpUtil.getIpPort(8080);
        Assertions.assertNotNull(ip);
        Assertions.assertFalse(ip.isBlank());
        Assertions.assertEquals(ip + ":8080", ipPort);
    }

}
