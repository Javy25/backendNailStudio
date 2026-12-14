package com.nailstudio.backend;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Define los orígenes y métodos HTTP que pueden consumir la API desde el frontend. */
@Configuration
public class CorsConfig {

    private static final String PRODUCTION_FRONTEND_ORIGIN = "https://nailstudio-tienda.vercel.app";

    // Orígenes del frontend: Vercel, GitHub Pages y desarrollo local.
    @Value("${app.cors.allowed-origin-patterns:http://localhost:5173,http://127.0.0.1:5173,http://localhost:5174,http://127.0.0.1:5174,http://192.168.*.*:5173,http://192.168.*.*:5174,http://10.*.*.*:5173,http://10.*.*.*:5174,http://172.*.*.*:5173,http://172.*.*.*:5174,https://nailstudio-tienda.vercel.app,https://valentina0411005.github.io}")
    private String[] allowedOriginPatterns;

    /** Comparte con Spring Security las reglas CORS y expone el JWT devuelto en el encabezado. */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        Set<String> origins = new LinkedHashSet<>(Arrays.asList(allowedOriginPatterns));
        origins.add(PRODUCTION_FRONTEND_ORIGIN);
        configuration.setAllowedOriginPatterns(List.copyOf(origins));
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(Arrays.asList("*"));
        configuration.setExposedHeaders(Arrays.asList("Authorization", "X-Auth-Role"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}
