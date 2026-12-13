package com.nailstudio.backend.security;

import com.nailstudio.backend.model.Cliente;
import com.nailstudio.backend.repository.ClienteRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/** Lee el Bearer token, valida su firma y carga la identidad en el contexto de Spring Security. */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final ClienteRepository customers;

    public JwtAuthenticationFilter(JwtService jwtService, ClienteRepository customers) {
        this.jwtService = jwtService;
        this.customers = customers;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        String token = header != null && header.startsWith("Bearer ")
                ? header.substring(7).trim()
                : request.getCookies() == null
                        ? null
                        : Arrays.stream(request.getCookies())
                                .filter(cookie -> "NAILSTUDIO_AUTH".equals(cookie.getName()))
                                .map(jakarta.servlet.http.Cookie::getValue)
                                .findFirst()
                                .orElse(null);
        if (token == null || token.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            JwtService.IdentidadToken identidad = jwtService.verificarToken(token);
            Cliente customer = customers.findById(identidad.clienteId())
                    .filter(item -> item.getEstado() == null || "Activo".equalsIgnoreCase(item.getEstado()))
                    .orElseThrow(() -> new IllegalArgumentException("La cuenta está inactiva o ya no existe."));
            String currentRole = customer.getRol() == null ? "CLIENTE" : customer.getRol();
            if (!identidad.rol().equals(currentRole)) {
                throw new IllegalArgumentException("El rol de la cuenta cambió; inicia sesión nuevamente.");
            }
            String autoridad = "ROLE_" + identidad.rol();
            UsernamePasswordAuthenticationToken autenticacion =
                    new UsernamePasswordAuthenticationToken(
                            identidad.clienteId().toString(),
                            null,
                            List.of(new SimpleGrantedAuthority(autoridad)));
            SecurityContextHolder.getContext().setAuthentication(autenticacion);
            filterChain.doFilter(request, response);
        } catch (JwtException | IllegalArgumentException e) {
            SecurityContextHolder.clearContext();
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"error\":\"El token Bearer no es válido o expiró.\"}");
        }
    }
}
