package com.medilink.userservice.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Profile("user-demo")
class DemoLookupLog extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        chain.doFilter(request, response);
        String path = request.getRequestURI();
        if ("GET".equals(request.getMethod()) && path.matches("/api/users/[0-9]+")) {
            String correlation = request.getHeader("X-Correlation-Id");
            LoggerFactory.getLogger(DemoLookupLog.class).info("GET {} HTTP {} correlation={}", path,
                    response.getStatus(), correlation != null && correlation.matches("[0-9a-f-]{36}") ? correlation : "-");
        }
    }
}
