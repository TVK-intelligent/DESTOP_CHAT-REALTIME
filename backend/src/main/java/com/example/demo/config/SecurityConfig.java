package com.example.demo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtQueryParamFilter jwtQueryParamFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter, JwtQueryParamFilter jwtQueryParamFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.jwtQueryParamFilter = jwtQueryParamFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(request -> {
                    org.springframework.web.cors.CorsConfiguration config = new org.springframework.web.cors.CorsConfiguration();
                    config.setAllowedOriginPatterns(java.util.Arrays.asList("*")); // Allow all origins (ngrok URLs are
                                                                                   // dynamic)
                    config.setAllowedMethods(
                            java.util.Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "HEAD", "PATCH"));
                    config.setAllowedHeaders(java.util.Arrays.asList("*"));
                    config.setExposedHeaders(java.util.Arrays.asList("Authorization"));
                    config.setAllowCredentials(true);
                    config.setMaxAge(3600L);
                    return config;
                }))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authz -> authz
                        .requestMatchers("/", "/index.html", "/webterminal.html", "/terminal.html", "/css/**", "/js/**",
                                "/images/**",
                                "/api/auth/**", "/api/avatars/**", "/api/chat/**", "/ws", "/ws/**", "/ws-native",
                                "/ws-native/**",
                                "/ws-chat", "/ws-chat/**", "/terminal-ws", "/uploads/**")
                        .permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtQueryParamFilter, UsernamePasswordAuthenticationFilter.class) // Add query param
                                                                                                  // filter first
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class); // Then JWT
                                                                                                       // header filter

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
