package com.flashdeal.app.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.SecurityWebFiltersOrder;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.authentication.AuthenticationWebFilter;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Spring Security WebFlux 설정
 * - GraphQL 쿼리는 공개
 * - GraphQL 뮤테이션은 JWT 인증 필요
 * - GraphiQL, Actuator는 공개
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    private final JwtTokenProvider jwtTokenProvider;

    public SecurityConfig(JwtTokenProvider jwtTokenProvider) {
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .authorizeExchange(exchanges -> exchanges
                        .pathMatchers("/graphiql/**", "/actuator/**").permitAll()
                        .pathMatchers(HttpMethod.GET, "/graphql").permitAll()
                        // GraphQL POST - 쿼리/뮤테이션 모두 허용 (개별 뮤테이션 인가는 GraphQL 인터셉터로 처리)
                        .pathMatchers(HttpMethod.POST, "/graphql").permitAll()
                        .pathMatchers("/graphql/websocket").permitAll()
                        .anyExchange().authenticated()
                )
                .addFilterAt(jwtAuthenticationFilter(), SecurityWebFiltersOrder.AUTHENTICATION)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((exchange, e) -> {
                            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                            return exchange.getResponse().setComplete();
                        })
                )
                .build();
    }

    private WebFilter jwtAuthenticationFilter() {
        return (ServerWebExchange exchange, WebFilterChain chain) -> {
            String authHeader = exchange.getRequest().getHeaders().getFirst("Authorization");
            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                String token = authHeader.substring(7);
                if (jwtTokenProvider.isValid(token)) {
                    String userId = jwtTokenProvider.getUserId(token);
                    // 인증 정보를 요청 속성에 저장 (GraphQL 리졸버에서 접근 가능)
                    exchange.getAttributes().put("authenticatedUserId", userId);
                    exchange.getAttributes().put("userRoles", jwtTokenProvider.getRoles(token));
                }
            }
            return chain.filter(exchange);
        };
    }
}
