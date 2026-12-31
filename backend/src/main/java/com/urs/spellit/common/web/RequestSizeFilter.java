package com.urs.spellit.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** 본문이 지나치게 큰 요청은 읽기 전에 거부한다. 가장 큰 정상 요청(덱 저장)도 몇 KB 다 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1) // CorsFilter 다음
public class RequestSizeFilter extends OncePerRequestFilter {
    static final long MAX_BODY_SIZE = 64 * 1024;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > MAX_BODY_SIZE) {
            response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
        } else if (request.getHeader("Transfer-Encoding") != null) {
            // 길이를 알 수 없는 본문. 브라우저와 nginx 는 항상 길이를 보낸다
            response.setStatus(HttpServletResponse.SC_LENGTH_REQUIRED);
        } else {
            chain.doFilter(request, response);
        }
    }
}
