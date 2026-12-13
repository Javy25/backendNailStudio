package com.nailstudio.backend.controller;

import com.nailstudio.backend.model.Cliente;
import com.nailstudio.backend.service.AdminUserService;
import com.nailstudio.backend.service.AdminUserService.UserRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {

    private final AdminUserService users;

    public AdminUserController(AdminUserService users) {
        this.users = users;
    }

    @GetMapping
    public List<UserResponse> list() {
        return users.findAll().stream().map(this::response).toList();
    }

    @GetMapping("/{id}")
    public UserResponse get(@PathVariable long id) {
        return response(users.findById(id));
    }

    @PostMapping
    public ResponseEntity<UserResponse> create(@RequestBody UserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(response(users.create(request)));
    }

    @PutMapping("/{id}")
    public UserResponse update(@PathVariable long id, @RequestBody UserRequest request) {
        return response(users.update(id, request));
    }

    @PutMapping("/{id}/status")
    public UserResponse setStatus(@PathVariable long id, @RequestBody StatusRequest request) {
        return response(users.setStatus(id, request.isActive()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id, Authentication authentication) {
        users.delete(id, Long.parseLong(authentication.getName()));
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalidRequest(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(Map.of("message", exception.getMessage()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> duplicateEmail(DataIntegrityViolationException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", "Ya existe un usuario con ese correo."));
    }

    private UserResponse response(Cliente customer) {
        return new UserResponse(
                customer.getId().toString(),
                customer.getNombreCompleto(),
                customer.getEmail(),
                customer.getNumero() == null ? "" : customer.getNumero(),
                customer.getRol() == null ? "CLIENTE" : customer.getRol(),
                customer.getEstado() == null ? "Activo" : customer.getEstado(),
                customer.getFechaCreacion() == null
                        ? LocalDate.now().toString()
                        : customer.getFechaCreacion().toLocalDate().toString());
    }

    public record StatusRequest(boolean isActive) {
    }

    public record UserResponse(
            String id,
            String name,
            String email,
            String phone,
            String role,
            String status,
            String createdAt) {
    }
}
