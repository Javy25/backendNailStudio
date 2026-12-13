package com.nailstudio.backend.service;

import com.nailstudio.backend.model.Cliente;
import com.nailstudio.backend.repository.CarritoNailStudioRepository;
import com.nailstudio.backend.repository.ClienteRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class AdminUserService {

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Set<String> ROLES = Set.of("ADMIN", "VENDEDOR", "CLIENTE");
    private static final Set<String> STATES = Set.of("Activo", "Inactivo");

    private final ClienteRepository customers;
    private final CarritoNailStudioRepository carts;
    private final PasswordEncoder passwordEncoder;

    public AdminUserService(
            ClienteRepository customers,
            CarritoNailStudioRepository carts,
            PasswordEncoder passwordEncoder) {
        this.customers = customers;
        this.carts = carts;
        this.passwordEncoder = passwordEncoder;
    }

    public List<Cliente> findAll() {
        return customers.findAll().stream()
                .sorted((left, right) -> left.getNombreCompleto().compareToIgnoreCase(right.getNombreCompleto()))
                .toList();
    }

    public Cliente findById(long id) {
        return customers.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el usuario."));
    }

    public Cliente create(UserRequest request) {
        validate(request, true);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (customers.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe un usuario con ese correo.");
        }

        Cliente customer = new Cliente();
        apply(customer, request, email);
        customer.setContrasena(passwordEncoder.encode(request.password()));
        customer.setFechaCreacion(LocalDateTime.now());
        return customers.save(customer);
    }

    public Cliente update(long id, UserRequest request) {
        validate(request, false);
        Cliente customer = findById(id);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (customers.existsByEmailIgnoreCase(email) && !email.equalsIgnoreCase(customer.getEmail())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe un usuario con ese correo.");
        }
        String nextRole = backendRole(request.role());
        String nextStatus = status(request.status());
        ensureActiveAdministratorRemains(customer, nextRole, nextStatus);
        apply(customer, request, email);
        if (request.password() != null && !request.password().isBlank()) {
            customer.setContrasena(passwordEncoder.encode(request.password()));
        }
        return customers.save(customer);
    }

    public Cliente setStatus(long id, boolean active) {
        Cliente customer = findById(id);
        String nextStatus = active ? "Activo" : "Inactivo";
        ensureActiveAdministratorRemains(customer, role(customer.getRol()), nextStatus);
        customer.setEstado(nextStatus);
        return customers.save(customer);
    }

    @Transactional
    public void delete(long id, long currentUserId) {
        Cliente customer = findById(id);
        if (customer.getId() == currentUserId) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No puedes eliminar tu propia cuenta.");
        }
        ensureActiveAdministratorRemains(customer, role(customer.getRol()), "Inactivo");
        carts.findByCliente_Id(id).ifPresent(carts::delete);
        customers.delete(customer);
    }

    private void ensureActiveAdministratorRemains(Cliente customer, String nextRole, String nextStatus) {
        if (!"ADMIN".equals(role(customer.getRol()))
                || ("ADMIN".equals(nextRole) && "Activo".equalsIgnoreCase(nextStatus))) {
            return;
        }
        long activeAdmins = customers.findAll().stream()
                .filter(user -> "ADMIN".equals(role(user.getRol())))
                .filter(user -> "Activo".equalsIgnoreCase(user.getEstado()))
                .filter(user -> !user.getId().equals(customer.getId()))
                .count();
        if (activeAdmins == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Debe quedar al menos un administrador activo.");
        }
    }

    private void apply(Cliente customer, UserRequest request, String email) {
        customer.setNombreCompleto(request.name().trim());
        customer.setEmail(email);
        customer.setNumero(request.phone().trim());
        customer.setRol(backendRole(request.role()));
        customer.setEstado(status(request.status()));
    }

    private void validate(UserRequest request, boolean creating) {
        if (request == null || request.name() == null || request.name().trim().length() < 2
                || request.name().trim().length() > 150
                || request.email() == null || request.email().trim().length() > 254
                || !EMAIL.matcher(request.email().trim()).matches()
                || request.phone() == null || request.phone().trim().length() < 8
                || request.phone().trim().length() > 32
                || request.role() == null || !ROLES.contains(backendRole(request.role()))
                || (request.status() != null && STATES.stream()
                        .noneMatch(state -> state.equalsIgnoreCase(request.status().trim())))
                || (creating && (request.password() == null
                        || request.password().length() < 8 || request.password().length() > 72))
                || (!creating && request.password() != null && !request.password().isBlank()
                        && (request.password().length() < 8 || request.password().length() > 72))) {
            throw new IllegalArgumentException(
                    "Completa nombre, correo, teléfono, rol y estado válidos; la contraseña debe tener entre 8 y 72 caracteres.");
        }
    }

    private String backendRole(String role) {
        return switch (role == null ? "" : role.trim().toLowerCase(Locale.ROOT)) {
            case "admin", "administrator" -> "ADMIN";
            case "vendedor", "seller" -> "VENDEDOR";
            case "cliente", "customer" -> "CLIENTE";
            default -> "";
        };
    }

    private String role(String role) {
        return ROLES.contains(role) ? role : "CLIENTE";
    }

    private String status(String status) {
        return "Inactivo".equalsIgnoreCase(status) ? "Inactivo" : "Activo";
    }

    public record UserRequest(
            String name,
            String email,
            String phone,
            String role,
            String status,
            String password) {
    }
}
