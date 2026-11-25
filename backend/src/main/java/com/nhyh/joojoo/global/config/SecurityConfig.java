package com.nhyh.joojoo.global.config;

import com.nhyh.joojoo.global.auth.jwt.JwtAuthenticationEntryPoint;
import com.nhyh.joojoo.global.auth.jwt.JwtAuthenticationFilter;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * 기본 보안 설정.
 * - 세션을 사용하지 않는 STATELESS JWT 기반 인증 전제
 * - 인증/문서 엔드포인트는 공개, 그 외는 인증 필요
 * - 보호 엔드포인트는 JwtAuthenticationFilter 로 access token 을 검증한다
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private static final String[] PUBLIC_ENDPOINTS = {
            "/api/v1/auth/**",
            "/api/v1/users/nickname-availability",  // 닉네임 중복 확인. 온보딩 전에도 호출할 수 있어야 하므로 공개
            "/ws/**",              // WebSocket(STOMP) 핸드셰이크. 인증은 STOMP CONNECT 인터셉터에서 처리
            "/actuator/health/**",  // 배포 헬스체크 + 무중단 배포 probe(readiness/liveness). 내부(127.0.0.1)에서만 접근하며 상세 정보는 비노출
            "/actuator/prometheus",// Prometheus 스크레이프. 외부 노출은 인프라(네트워크/IP)에서 차단 전제
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/v1/api-docs/**"
    };

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final CorsProperties corsProperties;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .httpBasic(httpBasic -> httpBasic.disable())
                .formLogin(formLogin -> formLogin.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(exception ->
                        exception.authenticationEntryPoint(jwtAuthenticationEntryPoint))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * CORS 설정. refresh token 을 HttpOnly 쿠키로 주고받기 위해 credentials 를 허용하며,
     * 이 경우 origin 은 와일드카드(*)를 쓸 수 없으므로 프로퍼티로 지정한 origin 목록만 허용한다.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(corsProperties.allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
