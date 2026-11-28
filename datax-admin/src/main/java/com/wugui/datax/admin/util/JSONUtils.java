package com.wugui.datax.admin.util;

import com.wugui.datax.admin.core.util.JacksonUtil;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * DataX JSON 用户名密码加解密（已迁移至 Jackson 3）
 *
 * @author zhouhongfa@gz-yibo.com
 * @ClassName JSONUtils
 * @Version 1.0
 * @since 2019/7/31 14:54
 */
public class JSONUtils {

    /**
     * decrypt 解密
     */
    public static Integer decrypt = 0;
    /**
     * encrypt 加密
     */
    public static Integer encrypt = 1;

    /**
     * @param content
     * @param key
     * @param changeType 0解密 or 1加密
     * @return
     */
    public static ObjectNode change(String content, String key, Integer changeType) {
        JsonNode root = JacksonUtil.readTree(content);
        if (!(root instanceof ObjectNode contentObj)) {
            return null;
        }
        ObjectNode keyObj = resolveObjectNode(contentObj.get(key));
        if (keyObj == null) {
            return null;
        }
        ObjectNode params = resolveObjectNode(keyObj.get("parameter"));
        if (params == null) {
            return keyObj;
        }
        String rawUsername = params.hasNonNull("username") ? params.get("username").asText() : null;
        String rawPassword = params.hasNonNull("password") ? params.get("password").asText() : null;
        String dUsername = null;
        String dPassword = null;
        if (decrypt.equals(changeType)) { // 解密
            if (rawUsername != null) {
                dUsername = AESUtil.decrypt(rawUsername);
            }
            if (rawPassword != null) {
                dPassword = AESUtil.decrypt(rawPassword);
            }
        } else if (encrypt.equals(changeType)) { // 加密
            if (rawUsername != null) {
                dUsername = AESUtil.encrypt(rawUsername);
            }
            if (rawPassword != null) {
                dPassword = AESUtil.encrypt(rawPassword);
            }
        }
        if (rawUsername != null) {
            params.put("username", dUsername == null ? rawUsername : dUsername);
        }
        if (rawPassword != null) {
            params.put("password", dPassword == null ? rawPassword : dPassword);
        }
        keyObj.set("parameter", params);
        return keyObj;
    }

    /**
     * @param jsonStr
     * @param changeType 0解密 or 1加密
     * @return jsonStr
     */
    public static String changeJson(String jsonStr, Integer changeType) {
        JsonNode root = JacksonUtil.readTree(jsonStr);
        if (!(root instanceof ObjectNode json)) {
            return jsonStr;
        }
        JsonNode jobNode = json.get("job");
        if (!(jobNode instanceof ObjectNode job)) {
            return jsonStr;
        }
        JsonNode contentsNode = job.get("content");
        if (!(contentsNode instanceof ArrayNode contents)) {
            return jsonStr;
        }
        for (int i = 0; i < contents.size(); i++) {
            JsonNode item = contents.get(i);
            if (!(item instanceof ObjectNode itemObj)) {
                continue;
            }
            String contentStr = JacksonUtil.writeValueAsString(itemObj);
            if (decrypt.equals(changeType)) { // 解密
                ObjectNode reader = change(contentStr, "reader", decrypt);
                ObjectNode writer = change(contentStr, "writer", decrypt);
                if (reader != null) {
                    itemObj.set("reader", reader);
                }
                if (writer != null) {
                    itemObj.set("writer", writer);
                }
            } else if (encrypt.equals(changeType)) { // 加密
                ObjectNode reader = change(contentStr, "reader", encrypt);
                ObjectNode writer = change(contentStr, "writer", encrypt);
                if (reader != null) {
                    itemObj.set("reader", reader);
                }
                if (writer != null) {
                    itemObj.set("writer", writer);
                }
            }
        }
        return JacksonUtil.writeValueAsString(json);
    }

    private static ObjectNode resolveObjectNode(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node instanceof ObjectNode objectNode) {
            return objectNode;
        }
        if (node.isString()) {
            JsonNode parsed = JacksonUtil.readTree(node.asText());
            if (parsed instanceof ObjectNode parsedObj) {
                return parsedObj;
            }
        }
        return null;
    }
}
