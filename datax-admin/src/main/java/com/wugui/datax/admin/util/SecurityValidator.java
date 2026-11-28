package com.wugui.datax.admin.util;

import org.apache.commons.lang3.StringUtils;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Centralized input security validator defending against SQL injection, JDBC URL parameter injection,
 * pagination DoS, and invalid SQL identifiers.
 */
public final class SecurityValidator {

    private SecurityValidator() {
    }

    public static final int MAX_PAGE_SIZE = 1000;

    private static final Pattern SAFE_COLUMN_PATTERN = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]{0,63}$");

    /**
     * External schema/table/column identifiers: allows optional schema.table and standard quoting
     * (`name`, "name", [name]) with alphanumeric, underscore, dollar, hyphen, dot. Disallows quotes/comments/semicolons.
     */
    private static final Pattern SAFE_IDENTIFIER_PATTERN = Pattern.compile(
            "^[`\"\\[]?[a-zA-Z0-9_$\\-\\u4e00-\\u9fa5]{1,128}[`\"\\]]?(\\.[`\"\\[]?[a-zA-Z0-9_$\\-\\u4e00-\\u9fa5]{1,128}[`\"\\]]?)?$"
    );

    private static final Pattern READ_ONLY_PREFIX = Pattern.compile("^(?i)(select|with)\\b");

    private static final Pattern FORBIDDEN_SQL_KEYWORDS = Pattern.compile(
            "(?i)\\b(insert|update|delete|drop|alter|truncate|create|grant|revoke|merge|replace|exec|execute|call|copy|load|outfile|dumpfile|shutdown|attach|detach|pragma)\\b"
    );

    private static final List<String> ALLOWED_JDBC_PREFIXES = List.of(
            "jdbc:mysql://",
            "jdbc:mariadb://",
            "jdbc:postgresql://",
            "jdbc:oracle:",
            "jdbc:sqlserver://",
            "jdbc:clickhouse:",
            "jdbc:ch:",
            "jdbc:phoenix:",
            "jdbc:hive2://",
            "jdbc:h2:"
    );

    /**
     * Dangerous JDBC URL parameters known to cause arbitrary file read, deserialization, or RCE across drivers.
     */
    private static final List<String> FORBIDDEN_JDBC_PARAMS = List.of(
            "allowloadlocalinfile",
            "allowurlinlocalinfile",
            "autodeserialize",
            "queryinterceptors",
            "statementinterceptors",
            "detectcustomcollations",
            "allowmultiqueries",
            "socketfactory",
            "socketfactoryarg",
            "sslfactory",
            "sslfactoryarg",
            "sslpasswordcallback",
            "loggerlevel",
            "loggerfile",
            "authenticationpluginclassname",
            "cleanupsavepoints",
            "init=",
            "runscript",
            "trace_level_file"
    );

    public static final Set<String> JOB_DATASOURCE_COLUMNS = Set.of(
            "id", "datasource_name", "datasource", "datasource_group",
            "status", "create_by", "create_date", "update_by", "update_date",
            "database_name", "comments"
    );

    public static final Set<String> JOB_REGISTRY_COLUMNS = Set.of(
            "id", "registry_group", "registry_key", "registry_value", "update_time"
    );

    /**
     * Validate a single column name against an explicit whitelist and strict identifier regex.
     *
     * @return sanitized snake_case column name, or null if invalid/not whitelisted
     */
    public static String validateWhitelistedColumn(String rawColumn, Set<String> whitelist) {
        if (StringUtils.isBlank(rawColumn)) {
            return null;
        }
        String col = PageUtils.toUnderlineCase(rawColumn.trim());
        if (col == null || !SAFE_COLUMN_PATTERN.matcher(col).matches()) {
            return null;
        }
        if (whitelist != null && !whitelist.contains(col)) {
            return null;
        }
        return col;
    }

    /**
     * Parse and validate comma-separated ORDER BY columns against an explicit whitelist.
     */
    public static List<String> validateSortColumns(String rawSortParam, Set<String> whitelist) {
        List<String> validCols = new ArrayList<>();
        if (StringUtils.isBlank(rawSortParam)) {
            return validCols;
        }
        for (String part : rawSortParam.split(",")) {
            String col = validateWhitelistedColumn(part, whitelist);
            if (col != null) {
                validCols.add(col);
            }
        }
        return validCols;
    }

    /**
     * Validate external database identifier (schema, table name, primary key column) against SQL injection.
     */
    public static String validateExternalIdentifier(String identifier, String fieldName) {
        if (StringUtils.isBlank(identifier)) {
            throw new IllegalArgumentException(fieldName + " 不能为空");
        }
        String trimmed = identifier.trim();
        if (trimmed.contains(";") || trimmed.contains("--") || trimmed.contains("/*") || trimmed.contains("*/")
                || trimmed.contains("'") || trimmed.contains("\r") || trimmed.contains("\n") || trimmed.contains("\0")) {
            throw new IllegalArgumentException("非法的" + fieldName + "标识符");
        }
        if (!SAFE_IDENTIFIER_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("非法的" + fieldName + "标识符: " + trimmed);
        }
        return trimmed;
    }

    /**
     * Escape single quotes inside a validated SQL string literal (e.g. schema name).
     */
    public static String escapeSqlStringLiteral(String literal) {
        if (literal == null) {
            return "";
        }
        return literal.replace("'", "''");
    }

    /**
     * Validate that a user-provided metadata probe SQL is strictly a single read-only SELECT/WITH statement.
     *
     * @return cleaned SQL string without trailing semicolon
     */
    public static String validateReadOnlySelectSql(String rawSql) {
        if (StringUtils.isBlank(rawSql)) {
            throw new IllegalArgumentException("查询 SQL 不能为空");
        }
        String cleaned = rawSql.trim();
        while (cleaned.endsWith(";")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1).trim();
        }
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("查询 SQL 不能为空");
        }
        // Reject SQL comments and stacked statements
        if (cleaned.contains(";") || cleaned.contains("--") || cleaned.contains("/*") || cleaned.contains("*/") || cleaned.contains("\0")) {
            throw new IllegalArgumentException("查询 SQL 不允许包含多语句或注释符号");
        }
        if (!READ_ONLY_PREFIX.matcher(cleaned).find()) {
            throw new IllegalArgumentException("仅允许执行只读 SELECT 查询语句");
        }
        // Strip string literals before keyword scanning to avoid false positives inside quotes
        String withoutLiterals = cleaned.replaceAll("'([^']|'')*'", "''");
        if (FORBIDDEN_SQL_KEYWORDS.matcher(withoutLiterals).find()) {
            throw new IllegalArgumentException("查询 SQL 包含不允许的写操作或危险关键字");
        }
        return cleaned;
    }

    /**
     * Validate JDBC URL protocol and reject dangerous driver parameters (e.g. allowLoadLocalInfile, autoDeserialize,
     * socketFactory, INIT=RUNSCRIPT).
     */
    public static void validateJdbcUrl(String jdbcUrl) {
        if (StringUtils.isBlank(jdbcUrl)) {
            throw new IllegalArgumentException("JDBC URL 不能为空");
        }
        String trimmed = jdbcUrl.trim();
        if (trimmed.contains("\r") || trimmed.contains("\n") || trimmed.contains("\0")) {
            throw new IllegalArgumentException("JDBC URL 包含非法控制字符");
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        boolean allowedPrefix = false;
        for (String prefix : ALLOWED_JDBC_PREFIXES) {
            if (lower.startsWith(prefix)) {
                allowedPrefix = true;
                break;
            }
        }
        if (!allowedPrefix) {
            throw new IllegalArgumentException("不支持或非法的 JDBC URL 协议");
        }

        // Check both raw and URL-decoded forms to prevent %xx bypasses
        String decodedLower = lower;
        try {
            decodedLower = URLDecoder.decode(trimmed, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException ignored) {
            // Malformed percent encoding; still check raw lower
        }

        // Normalize whitespace inside params
        String normalizedRaw = lower.replaceAll("\\s+", "");
        String normalizedDecoded = decodedLower.replaceAll("\\s+", "");

        for (String forbidden : FORBIDDEN_JDBC_PARAMS) {
            if (normalizedRaw.contains(forbidden) || normalizedDecoded.contains(forbidden)) {
                throw new IllegalArgumentException("JDBC URL 包含存在安全风险的连接参数: " + forbidden.replace("=", ""));
            }
        }
        if (lower.startsWith("jdbc:h2:") && (normalizedRaw.contains("alias") || normalizedDecoded.contains("alias"))) {
            throw new IllegalArgumentException("JDBC URL 包含存在安全风险的 H2 参数");
        }
    }

    public static int clampPageCurrent(int current) {
        return Math.max(1, current);
    }

    public static int clampPageSize(int size) {
        if (size <= 0) {
            return 10;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    public static int computeOffset(int current, int size) {
        int safeCurrent = clampPageCurrent(current);
        int safeSize = clampPageSize(size);
        long offset = (long) (safeCurrent - 1) * safeSize;
        return offset > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) offset;
    }
}
