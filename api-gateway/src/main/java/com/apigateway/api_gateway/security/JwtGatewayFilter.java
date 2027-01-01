package com.apigateway.api_gateway.security;

import io.jsonwebtoken.Claims;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Set;

@Component
public class JwtGatewayFilter implements GlobalFilter, Ordered {

    private static final String HEADER_USER_EMAIL = "X-User-Email";
    private static final String HEADER_USER_ROLE = "X-User-Role";
    private static final String HEADER_USER_ID = "X-User-Id";

    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/auth/login",
            "/auth/register",
            "/auth/verifyotp",
            "/auth/forgetpass",
            "/auth/resetpass",
            "/auth/refresh"
    );

    private final JwtUtil jwtUtil;

    public JwtGatewayFilter(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public int getOrder() {
        return -1;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        HttpMethod method = exchange.getRequest().getMethod();

        // Always strip client-supplied identity headers to prevent spoofing
        ServerHttpRequest sanitizedRequest = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(HEADER_USER_EMAIL);
                    headers.remove(HEADER_USER_ROLE);
                    headers.remove(HEADER_USER_ID);
                })
                .build();
        ServerWebExchange sanitizedExchange = exchange.mutate().request(sanitizedRequest).build();

        // Allow CORS preflight, public auth endpoints, WebSocket handshakes, and actuator health
        if (HttpMethod.OPTIONS.equals(method)
                || PUBLIC_PATHS.contains(path)
                || path.startsWith("/ws/")
                || path.equals("/ws")
                || path.startsWith("/actuator/health")) {
            return chain.filter(sanitizedExchange);
        }

        String authHeader = sanitizedRequest.getHeaders().getFirst("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return unauthorized(sanitizedExchange);
        }

        String token = authHeader.substring(7).trim();
        if (token.isEmpty()) {
            return unauthorized(sanitizedExchange);
        }

        try {
            Claims claims = jwtUtil.getClaims(token);
            String email = claims.getSubject();
            Object roleClaim = claims.get("role");
            Object userIdClaim = claims.get("userId");

            String role = roleClaim != null ? String.valueOf(roleClaim) : "";
            String userId = userIdClaim != null ? String.valueOf(userIdClaim) : "";

            ServerWebExchange mutatedExchange = sanitizedExchange.mutate()
                    .request(builder -> builder
                            .header(HEADER_USER_EMAIL, email != null ? email : "")
                            .header(HEADER_USER_ROLE, role)
                            .header(HEADER_USER_ID, userId))
                    .build();

            return chain.filter(mutatedExchange);
        } catch (Exception e) {
            return unauthorized(sanitizedExchange);
        }
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        return response.setComplete();
    }
}
