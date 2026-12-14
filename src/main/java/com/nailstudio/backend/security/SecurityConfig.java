package com.nailstudio.backend.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/** Configura autorización sin estado, rutas públicas y operaciones privadas protegidas por JWT. */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtFilter) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> {
                            response.setStatus(401);
                            response.setContentType("application/json");
                            response.setCharacterEncoding("UTF-8");
                            response.getWriter().write("{\"error\":\"Se requiere un token Bearer válido.\"}");
                        })
                        .accessDeniedHandler((request, response, exception) -> {
                            response.setStatus(403);
                            response.setContentType("application/json");
                            response.setCharacterEncoding("UTF-8");
                            response.getWriter().write("{\"error\":\"No tienes permiso para este recurso.\"}");
                        }))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/images/**").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/clientes",
                                "/api/clientes",
                                "/api/v1/clientes/login",
                                "/api/clientes/login",
                                "/api/v1/clientes/password-recovery",
                                "/api/clientes/password-recovery",
                                "/api/v1/clientes/password-reset",
                                "/api/clientes/password-reset",
                                "/api/v1/clientes/logout",
                                "/api/clientes/logout",
                                "/api/contacto",
                                "/api/v1/contacto",
                                "/api/v1/reservations",
                                "/api/v1/payments/mercadopago/webhook").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/payments/methods",
                                "/api/v1/payments/mercadopago/status/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/reservations/mine")
                        .hasRole("CLIENTE")
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/services/**",
                                "/api/v1/categories/**",
                                "/api/v1/promotions/**",
                                "/api/v1/reservations/*",
                                "/api/v1/clientes/session",
                                "/api/clientes/session").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/reservations")
                        .hasAnyRole("ADMIN", "VENDEDOR")
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/cart/**").hasRole("CLIENTE")
                        .requestMatchers("/api/v1/services/**", "/api/v1/categories/**",
                                "/api/v1/promotions/**", "/api/v1/reservations/**",
                                "/api/v1/contacto")
                        .hasRole("ADMIN")
                        .anyRequest().denyAll())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
    /** Usa BCrypt para almacenar contraseñas nuevas y migrar las antiguas al iniciar sesión. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Evita que Spring Boot registre el filtro JWT dos veces fuera de la cadena de seguridad. */
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterServletRegistration(
            JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

}
