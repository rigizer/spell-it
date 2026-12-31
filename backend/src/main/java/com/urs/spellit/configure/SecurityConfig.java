package com.urs.spellit.configure;

import com.urs.spellit.security.jwt.AccessTokenService;
import com.urs.spellit.security.jwt.JwtAccessDeniedHandler;
import com.urs.spellit.security.jwt.JwtAuthenticationEntryPoint;
import com.urs.spellit.security.jwt.JwtFilter;
import jakarta.servlet.DispatcherType;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@RequiredArgsConstructor
public class SecurityConfig {
    private final AccessTokenService accessTokenService;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final JwtAccessDeniedHandler jwtAccessDeniedHandler;
    @Value("${springdoc.swagger-ui.enabled}")
    private boolean swaggerEnabled;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            // CSRF 설정 Disable
            .csrf(csrf -> csrf.disable())

            // exception handling 할 때 우리가 만든 클래스를 추가
            .exceptionHandling(handling -> handling
                .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                .accessDeniedHandler(jwtAccessDeniedHandler))

            .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))

            // 시큐리티는 기본적으로 세션을 사용
            // 여기서는 세션을 사용하지 않기 때문에 세션 설정을 Stateless 로 설정
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

            .authorizeHttpRequests(auth -> {
                // 예외 발생 시 내부적으로 /error 로 넘어가는 요청은 원래 상태 코드를 그대로 응답
                auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
                // 로그인, 회원가입 API 는 토큰이 없는 상태에서 요청이 들어오기 때문에 permitAll 설정
                // 소켓은 연결한 뒤 첫 메시지로 인증한다
                auth.requestMatchers("/auth/withdrawal", "/auth/logout").authenticated(); // 본인만 가능
                auth.requestMatchers("/auth/**", "/socket", "/member/**").permitAll();
                if (swaggerEnabled) {
                    auth.requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll();
                }
                auth.anyRequest().authenticated();   // 나머지 API 는 전부 인증 필요
            })

            // 토큰의 인증 정보를 SecurityContext 에 저장하는 필터
            .addFilterBefore(new JwtFilter(accessTokenService), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
