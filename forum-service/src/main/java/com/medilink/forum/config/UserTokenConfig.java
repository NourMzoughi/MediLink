package com.medilink.forum.config;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@Configuration
public class UserTokenConfig {
    @Bean
    RequestInterceptor userToken() {
        return request -> {
            if ("user-service".equals(request.feignTarget().name())
                    && SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt) {
                request.header("Authorization", "Bearer " + jwt.getToken().getTokenValue());
            }
        };
    }
}
