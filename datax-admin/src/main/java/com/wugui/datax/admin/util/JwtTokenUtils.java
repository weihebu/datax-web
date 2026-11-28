package com.wugui.datax.admin.util;

import com.wugui.datax.admin.core.util.JacksonUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.AbstractDeserializer;
import io.jsonwebtoken.io.AbstractSerializer;
import io.jsonwebtoken.io.DeserializationException;
import io.jsonwebtoken.io.Deserializer;
import io.jsonwebtoken.io.SerializationException;
import io.jsonwebtoken.io.Serializer;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.wugui.datatx.core.util.Constants.SPLIT_COMMA;

/**
 * Created by jingwk on 2019/12/01
 */
public class JwtTokenUtils {

    public static final String TOKEN_HEADER = "Authorization";
    public static final String TOKEN_PREFIX = "Bearer ";
    public static final String DEFAULT_SECRET = "datax_admin";

    private static final String ISS = "admin";

    // 角色的key
    private static final String ROLE_CLAIMS = "rol";

    // 默认过期时间86400秒（24小时）
    private static final long DEFAULT_EXPIRATION = 86400L;

    private static volatile String currentSecret = DEFAULT_SECRET;
    private static volatile SecretKey secretKey = initSecretKey(DEFAULT_SECRET);
    private static volatile long expirationSeconds = DEFAULT_EXPIRATION;

    private static final Serializer<Map<String, ?>> JACKSON_SERIALIZER = new AbstractSerializer<>() {
        @Override
        protected void doSerialize(Map<String, ?> map, OutputStream out) throws Exception {
            JacksonUtil.getInstance().writeValue(out, map);
        }
    };

    private static final Deserializer<Map<String, ?>> JACKSON_DESERIALIZER = new AbstractDeserializer<>() {
        @Override
        @SuppressWarnings("unchecked")
        protected Map<String, ?> doDeserialize(Reader reader) throws Exception {
            try {
                return JacksonUtil.getInstance().readValue(reader, Map.class);
            } catch (Exception e) {
                throw new DeserializationException("Unable to deserialize JWT JSON payload", e);
            }
        }
    };

    /**
     * Configure JWT signing secret and token TTL (invoked at Spring startup by JobAdminConfig).
     */
    public static void configure(String secret, long ttlSeconds) {
        String effectiveSecret = (secret != null && !secret.trim().isEmpty()) ? secret.trim() : DEFAULT_SECRET;
        currentSecret = effectiveSecret;
        secretKey = initSecretKey(effectiveSecret);
        expirationSeconds = ttlSeconds > 0 ? ttlSeconds : DEFAULT_EXPIRATION;
    }

    public static boolean isUsingDefaultSecret() {
        return DEFAULT_SECRET.equals(currentSecret);
    }

    private static SecretKey initSecretKey(String secret) {
        try {
            byte[] keyBytes = MessageDigest.getInstance("SHA-512").digest(secret.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(keyBytes, "HmacSHA512");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Failed to initialize HmacSHA512 key", e);
        }
    }

    // 创建token
    public static String createToken(Integer id, String username, String role, boolean isRememberMe) {
        long baseExp = expirationSeconds;
        long expiration = isRememberMe ? 7L * baseExp : baseExp;
        HashMap<String, Object> map = new HashMap<>();
        map.put(ROLE_CLAIMS, role);
        Date now = new Date();
        return Jwts.builder()
                .json(JACKSON_SERIALIZER)
                .claims(map)
                .issuer(ISS)
                .subject(id + SPLIT_COMMA + username)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expiration * 1000L))
                .signWith(secretKey, Jwts.SIG.HS512)
                .compact();
    }

    /**
     * Verify signature and expiration once, returning parsed Claims.
     */
    public static Claims parseClaims(String token) {
        return Jwts.parser()
                .json(JACKSON_DESERIALIZER)
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public static String extractUsername(Claims claims) {
        if (claims == null || claims.getSubject() == null) {
            return null;
        }
        String[] parts = claims.getSubject().split(SPLIT_COMMA, 2);
        return parts.length > 1 ? parts[1] : null;
    }

    public static Integer extractUserId(Claims claims) {
        if (claims == null || claims.getSubject() == null) {
            return null;
        }
        String[] parts = claims.getSubject().split(SPLIT_COMMA, 2);
        return parts.length > 0 ? Integer.parseInt(parts[0]) : null;
    }

    public static String extractUserRole(Claims claims) {
        if (claims == null) {
            return null;
        }
        Object role = claims.get(ROLE_CLAIMS);
        return role != null ? role.toString() : null;
    }

    // 从token中获取用户名
    public static String getUsername(String token) {
        List<String> userInfo = Arrays.asList(getTokenBody(token).getSubject().split(SPLIT_COMMA));
        return userInfo.get(1);
    }

    // 从token中获取用户ID
    public static Integer getUserId(String token) {
        List<String> userInfo = Arrays.asList(getTokenBody(token).getSubject().split(SPLIT_COMMA));
        return Integer.parseInt(userInfo.get(0));
    }

    // 获取用户角色
    public static String getUserRole(String token) {
        return (String) getTokenBody(token).get(ROLE_CLAIMS);
    }

    // 是否已过期
    public static boolean isExpiration(String token) {
        try {
            return getTokenBody(token).getExpiration().before(new Date());
        } catch (ExpiredJwtException e) {
            return true;
        }
    }

    private static Claims getTokenBody(String token) {
        return parseClaims(token);
    }
}
