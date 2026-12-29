package com.medilink.eventvolunteer.client;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

public class UserBearerConfig {
    @Bean
    RequestInterceptor userBearer() {
        return request -> {
            if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt) {
                request.header("Authorization", "Bearer " + jwt.getToken().getTokenValue());
            }
        };
    }
}
