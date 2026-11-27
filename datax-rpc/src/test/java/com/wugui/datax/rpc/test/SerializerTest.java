package com.wugui.datax.rpc.test;

import com.wugui.datax.rpc.serialize.Serializer;
import com.wugui.datax.rpc.serialize.impl.HessianSerializer;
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
    public void testHessianSerializeAndDeserialize() throws Exception {
        Serializer serializer = HessianSerializer.class.getDeclaredConstructor().newInstance();
        Assertions.assertNotNull(serializer);

        String text = (String) serializer.deserialize(serializer.serialize("ddddddd"), String.class);
        Assertions.assertEquals("ddddddd", text);

        Map<String, String> map = new HashMap<>();
        map.put("aaa", "111");
        map.put("bbb", "222");
        Map<String, String> restored = (Map<String, String>) serializer.deserialize(serializer.serialize(map), Map.class);
        Assertions.assertEquals("111", restored.get("aaa"));
        Assertions.assertEquals("222", restored.get("bbb"));
    }

}
