package com.nailstudio.backend.controller;

import com.nailstudio.backend.dto.LoginDTO;
import com.nailstudio.backend.dto.PasswordRecoveryRequest;
import com.nailstudio.backend.dto.PasswordResetRequest;
import com.nailstudio.backend.model.Cliente;
import com.nailstudio.backend.service.ClienteService;
import com.nailstudio.backend.service.PasswordRecoveryService;
import com.nailstudio.backend.security.JwtService;
import com.nailstudio.backend.repository.ClienteRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.Map;

/** Gestiona el registro e inicio de sesión de clientes de NailStudio. */
@RestController
@RequestMapping({"/api/v1/clientes", "/api/clientes"})
public class ClienteController {

    private final ClienteService service;
    private final ClienteRepository customers;
    private final JwtService jwtService;
    private final PasswordRecoveryService passwordRecoveryService;
    private final boolean authCookieSecure;
    private final String authCookieSameSite;

    public ClienteController(
            ClienteService service,
            ClienteRepository customers,
            JwtService jwtService,
            PasswordRecoveryService passwordRecoveryService,
            @Value("${app.auth-cookie.secure:false}") boolean authCookieSecure,
            @Value("${app.auth-cookie.same-site:Lax}") String authCookieSameSite) {
        this.service = service;
        this.customers = customers;
        this.jwtService = jwtService;
        this.passwordRecoveryService = passwordRecoveryService;
        this.authCookieSecure = authCookieSecure;
        this.authCookieSameSite = authCookieSameSite;
    }

    /** Registra una cuenta de tienda. */
    @PostMapping
    public ResponseEntity<Cliente> create(@RequestBody Cliente c) {
        Cliente saved = service.register(c);
        return ResponseEntity.ok(saved);
    }

    @ExceptionHandler({IllegalArgumentException.class, DataIntegrityViolationException.class})
    public ResponseEntity<Map<String, String>> registrationError(RuntimeException exception) {
        String message = exception instanceof IllegalArgumentException
                ? exception.getMessage()
                : "Ya existe una cuenta con ese correo.";
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> recoveryError(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode())
                .body(Map.of("message", exception.getReason() == null
                        ? "No se pudo completar la solicitud."
                        : exception.getReason()));
    }

    /** Comprueba las credenciales locales y responde 401 si no coinciden. */
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginDTO loginDTO) {
        return service.login(loginDTO.getEmail(), loginDTO.getContrasena())
                .<ResponseEntity<?>>map(this::respuestaAutenticada)
                .orElseGet(() -> ResponseEntity.status(401).body("Credenciales incorrectas o usuario no encontrado"));
    }

    @PostMapping("/password-recovery")
    public ResponseEntity<Map<String, String>> requestPasswordRecovery(
            @RequestBody PasswordRecoveryRequest request) {
        passwordRecoveryService.requestReset(request == null ? null : request.email());
        return ResponseEntity.accepted().body(Map.of(
                "message",
                "Si existe una cuenta con ese correo, recibirás instrucciones para recuperar tu contraseña."));
    }

    @PostMapping("/password-reset")
    public ResponseEntity<Void> resetPassword(@RequestBody PasswordResetRequest request) {
        passwordRecoveryService.resetPassword(
                request == null ? null : request.token(),
                request == null ? null : request.password());
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<Cliente> respuestaAutenticada(Cliente cliente) {
        String role = jwtService.obtenerRol(cliente);
        if (!role.equals(cliente.getRol())) {
            cliente.setRol(role);
            service.save(cliente);
        }
        String token = jwtService.crearToken(cliente);
        return ResponseEntity.ok()
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-Auth-Role", role)
                .header(HttpHeaders.SET_COOKIE, authCookie(token, Duration.ofHours(12)).toString())
                .body(cliente);
    }

    @GetMapping("/session")
    public ResponseEntity<Cliente> session(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getName())) {
            return ResponseEntity.noContent().build();
        }

        try {
            long customerId = Long.parseLong(authentication.getName());
            return customers.findById(customerId)
                    .map(customer -> ResponseEntity.ok()
                            .header("X-Auth-Role", authentication.getAuthorities().stream()
                                    .map(authority -> authority.getAuthority().replaceFirst("^ROLE_", ""))
                                    .findFirst()
                                    .orElse("CLIENTE"))
                            .body(customer))
                    .orElseGet(() -> ResponseEntity.noContent().build());
        } catch (NumberFormatException exception) {
            return ResponseEntity.noContent().build();
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, authCookie("", Duration.ZERO).toString())
                .build();
    }

    private ResponseCookie authCookie(String token, Duration maxAge) {
        return ResponseCookie.from("NAILSTUDIO_AUTH", token)
                .httpOnly(true)
                .secure(authCookieSecure)
                .sameSite(authCookieSameSite)
                .path("/api")
                .maxAge(maxAge)
                .build();
    }

}
