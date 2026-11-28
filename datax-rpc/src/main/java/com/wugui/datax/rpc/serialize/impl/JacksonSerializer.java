package com.wugui.datax.rpc.serialize.impl;

import com.wugui.datax.rpc.serialize.Serializer;
import com.wugui.datax.rpc.util.XxlRpcException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

import java.lang.reflect.Type;

/**
 * Jackson 3 based RPC serializer replacing legacy Hessian without unsafe polymorphic AutoType.
 */
public class JacksonSerializer extends Serializer {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    public static JsonMapper getMapper() {
        return JSON_MAPPER;
    }

    @Override
    public <T> byte[] serialize(T obj) {
        try {
            return JSON_MAPPER.writeValueAsBytes(obj);
        } catch (Exception e) {
            throw new XxlRpcException(e);
        }
    }

    @Override
    public <T> Object deserialize(byte[] bytes, Class<T> clazz) {
        try {
            return JSON_MAPPER.readValue(bytes, clazz);
        } catch (Exception e) {
            throw new XxlRpcException(e);
        }
    }

    /**
     * Convert a loosely typed JSON value (e.g. Map/List/Number) into the exact declared Java parameter or return type.
     */
    public static Object convertValue(Object value, Type targetType) {
        if (value == null || targetType == null || targetType == Void.TYPE || targetType == Object.class) {
            return value;
        }
        if (targetType instanceof Class<?> cls && cls.isInstance(value)) {
            return value;
        }
        JavaType javaType = JSON_MAPPER.constructType(targetType);
        return JSON_MAPPER.convertValue(value, javaType);
    }
}
