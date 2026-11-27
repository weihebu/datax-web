package com.wugui.admin.core.util;

import com.wugui.datax.admin.core.util.JacksonUtil;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.wugui.datax.admin.core.util.JacksonUtil.writeValueAsString;

public class JacksonUtilTest {

    @Test
    public void shouldWriteValueAsString() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("aaa", "111");
        map.put("bbb", "222");

        String json = writeValueAsString(map);

        Assertions.assertEquals("{\"aaa\":\"111\",\"bbb\":\"222\"}", json);
    }

    @Test
    @SuppressWarnings("rawtypes")
    public void shouldReadValueAsObject() {
        String jsonString = "{\"aaa\":\"111\",\"bbb\":\"222\"}";

        Map result = JacksonUtil.readValue(jsonString, Map.class);

        Assertions.assertNotNull(result);
        Assertions.assertEquals("111", result.get("aaa"));
        Assertions.assertEquals("222", result.get("bbb"));
    }
}
