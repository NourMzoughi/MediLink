package com.medilink.gateway.cors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * CORS du front Angular, traité en tout premier (avant Spring Security et avant le routage).
 * <ul>
 *   <li>origine autorisée : ajoute Access-Control-Allow-Origin, et répond 200 directement aux requêtes OPTIONS
 *       préliminaires (sans jeton, sans appeler le microservice) ;</li>
 *   <li>une fois l'en-tête posé, le traitement CORS de la Gateway (globalcors) ne refait pas la vérification.</li>
 * </ul>
 * Origines : medilink.cors.allowed-origins (liste séparée par des virgules).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class FrontCorsFilter implements WebFilter {

    private static final Logger log = LoggerFactory.getLogger(FrontCorsFilter.class);
    private static final String METHODS = "GET, POST, PUT, PATCH, DELETE, OPTIONS";

    private final Set<String> allowedOrigins;

    public FrontCorsFilter(
            @Value("${medilink.cors.allowed-origins:http://localhost:4200,http://127.0.0.1:4200}") String origins) {
        this.allowedOrigins = Arrays.stream(origins.split(","))
                .map(String::trim)
                .map(o -> o.endsWith("/") ? o.substring(0, o.length() - 1) : o)
                .filter(o -> !o.isEmpty())
                .map(String::toLowerCase)
                .collect(Collectors.toUnmodifiableSet());
        log.info("CORS : origines autorisées {}", this.allowedOrigins);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String origin = request.getHeaders().getOrigin();
        if (origin == null || !allowedOrigins.contains(origin.toLowerCase())) {
            return chain.filter(exchange);
        }
        ServerHttpResponse response = exchange.getResponse();
        HttpHeaders headers = response.getHeaders();
        headers.set(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin);
        headers.add(HttpHeaders.VARY, HttpHeaders.ORIGIN);

        boolean preflight = HttpMethod.OPTIONS.equals(request.getMethod())
                && request.getHeaders().containsKey(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD);
        if (preflight) {
            String requested = request.getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS);
            headers.set(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, METHODS);
            headers.set(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                    requested == null || requested.isBlank() ? "Authorization, Content-Type, X-User-Id" : requested);
            headers.set(HttpHeaders.ACCESS_CONTROL_MAX_AGE, "3600");
            response.setStatusCode(HttpStatus.OK);
            return response.setComplete();
        }
        // CORS déjà réglé ici : on retire l'en-tête Origin de la requête transmise, pour que le contrôle CORS
        // interne de la Gateway (qui rejetait la requête : "origin is malformed") et celui des microservices
        // ne la traitent pas une seconde fois.
        ServerHttpRequest sansOrigin = request.mutate().headers(h -> h.remove(HttpHeaders.ORIGIN)).build();
        response.beforeCommit(() -> {
            var values = headers.get(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
            if (values != null && values.size() > 1) headers.set(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin);
            return Mono.empty();
        });
        log.debug("CORS accepte pour {} {} (origine {})", request.getMethod(), request.getPath(), origin);
        return chain.filter(exchange.mutate().request(sansOrigin).build());
    }
}
