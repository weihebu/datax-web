package com.wugui.datax.admin.util;

import com.google.common.collect.ImmutableList;
import org.apache.commons.lang3.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 分页工具类
 *
 * @author zhouhongfa@gz-yibo.com
 * @version 1.0
 * @since 2019/6/15
 */
public class PageUtils {
    /**
     * 用于保存分页查询用到的关键字
     */
    public static final List<String> PAGE_QUERY_KEY_LIST = ImmutableList.of("current", "size", "sortBy", "orderby", "order", "sort", "ifCount", "ascs", "descs");


    /**
     * 过滤pageHelper的参数、空值等
     * 返回查询条件
     *
     * @return
     */
    public static Map<String, Object> filterColumnQueryParams(Map<String, Object> map) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (map == null) {
            return result;
        }
        map.forEach((k, v) -> {
            if (StringUtils.isNotBlank(Objects.toString(v, "")) && !PAGE_QUERY_KEY_LIST.contains(k)) {
                result.put(k, v);
            }
        });
        return result;
    }

    /**
     * 返回pageHelper用到的参数
     *
     * @return
     */
    public static Map<String, Object> filterPageParams(Map<String, Object> map) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (map == null) {
            return result;
        }
        map.forEach((k, v) -> {
            if (StringUtils.isNotBlank(Objects.toString(v, "")) && PAGE_QUERY_KEY_LIST.contains(k)) {
                result.put(k, v);
            }
        });
        return result;
    }

    /**
     * Convert camelCase identifier to snake_case (replaces hutool StrUtil.toUnderlineCase).
     */
    public static String toUnderlineCase(String input) {
        if (StringUtils.isEmpty(input)) {
            return input;
        }
        StringBuilder sb = new StringBuilder(input.length() + 4);
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0 && input.charAt(i - 1) != '_' && !Character.isUpperCase(input.charAt(i - 1))) {
                    sb.append('_');
                }
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static boolean isLong(String str) {
        if (StringUtils.isBlank(str)) {
            return false;
        }
        try {
            Long.parseLong(str.trim());
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
