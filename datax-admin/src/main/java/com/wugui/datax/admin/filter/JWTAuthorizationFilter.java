package com.wugui.datax.admin.filter;

import com.wugui.datax.admin.core.api.R;
import com.wugui.datax.admin.core.util.JacksonUtil;
import com.wugui.datax.admin.exception.TokenIsExpiredException;
import com.wugui.datax.admin.util.JwtTokenUtils;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

/**
 * Created by jingwk on 2019/11/17
 */
public class JWTAuthorizationFilter extends BasicAuthenticationFilter {

    public JWTAuthorizationFilter(AuthenticationManager authenticationManager) {
        super(authenticationManager);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws IOException, ServletException {

        String tokenHeader = request.getHeader(JwtTokenUtils.TOKEN_HEADER);
        // 如果请求头中没有Authorization信息则直接放行
        if (tokenHeader == null || !tokenHeader.startsWith(JwtTokenUtils.TOKEN_PREFIX)) {
            chain.doFilter(request, response);
            return;
        }
        // 如果请求头中有token，则进行解析，并且设置认证信息
        try {
            UsernamePasswordAuthenticationToken authentication = getAuthentication(tokenHeader);
            if (authentication != null) {
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        } catch (TokenIsExpiredException e) {
            writeUnauthorized(response, e.getMessage());
            return;
        } catch (JwtException | IllegalArgumentException e) {
            writeUnauthorized(response, "无效的认证令牌，请重新登录");
            return;
        }
        super.doFilterInternal(request, response, chain);
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json; charset=utf-8");
        response.getWriter().write(JacksonUtil.writeValueAsString(R.failed(message)));
        response.getWriter().flush();
    }

    // 单次验签解析 Claims 并构建认证对象
    private UsernamePasswordAuthenticationToken getAuthentication(String tokenHeader) throws TokenIsExpiredException {
        String token = tokenHeader.substring(JwtTokenUtils.TOKEN_PREFIX.length()).trim();
        if (StringUtils.isBlank(token)) {
            throw new IllegalArgumentException("Empty bearer token");
        }
        try {
            Claims claims = JwtTokenUtils.parseClaims(token);
            String username = JwtTokenUtils.extractUsername(claims);
            String role = JwtTokenUtils.extractUserRole(claims);
            if (StringUtils.isNotBlank(username)) {
                List<SimpleGrantedAuthority> authorities = StringUtils.isNotBlank(role)
                        ? Collections.singletonList(new SimpleGrantedAuthority(role))
                        : Collections.emptyList();
                return new UsernamePasswordAuthenticationToken(username, null, authorities);
            }
            return null;
        } catch (ExpiredJwtException e) {
            throw new TokenIsExpiredException("登录时间过长，请退出重新登录");
        }
    }

}
