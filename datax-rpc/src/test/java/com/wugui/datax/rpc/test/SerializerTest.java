package com.wugui.datax.rpc.test;

import com.wugui.datax.rpc.remoting.net.params.XxlRpcRequest;
import com.wugui.datax.rpc.serialize.Serializer;
import com.wugui.datax.rpc.serialize.impl.JacksonSerializer;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

/**
 * @author xuxueli 2015-10-30 21:02:55
 */
public class SerializerTest {

    @Test
    @SuppressWarnings("unchecked")
    public void testJacksonSerializeAndDeserialize() throws Exception {
        Serializer serializer = JacksonSerializer.class.getDeclaredConstructor().newInstance();
        Assertions.assertNotNull(serializer);

        String text = (String) serializer.deserialize(serializer.serialize("ddddddd"), String.class);
        Assertions.assertEquals("ddddddd", text);

        Map<String, String> map = new HashMap<>();
        map.put("aaa", "111");
        map.put("bbb", "222");
        Map<String, String> restored = (Map<String, String>) serializer.deserialize(serializer.serialize(map), Map.class);
        Assertions.assertEquals("111", restored.get("aaa"));
        Assertions.assertEquals("222", restored.get("bbb"));

        XxlRpcRequest req = new XxlRpcRequest();
        req.setRequestId("req-1");
        req.setClassName("com.example.Demo");
        req.setMethodName("run");
        req.setParameterTypes(new Class<?>[]{int.class, long.class, String.class});
        req.setParameters(new Object[]{42, 9876543210L, "中文参数"});
        XxlRpcRequest restoredReq = (XxlRpcRequest) serializer.deserialize(serializer.serialize(req), XxlRpcRequest.class);
        Assertions.assertEquals("req-1", restoredReq.getRequestId());
        Assertions.assertArrayEquals(new Class<?>[]{int.class, long.class, String.class}, restoredReq.getParameterTypes());
        Assertions.assertEquals(42, JacksonSerializer.convertValue(restoredReq.getParameters()[0], int.class));
        Assertions.assertEquals(9876543210L, JacksonSerializer.convertValue(restoredReq.getParameters()[1], long.class));
        Assertions.assertEquals("中文参数", JacksonSerializer.convertValue(restoredReq.getParameters()[2], String.class));
    }

}
