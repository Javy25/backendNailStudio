package com.nailstudio.backend;

import com.nailstudio.backend.model.Cliente;
import com.nailstudio.backend.security.JwtService;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JwtServiceTest {

    @Test
    void assignsConfiguredBootstrapRolesToPasswordAccounts() {
        String secret = Base64.getEncoder().encodeToString(new byte[32]);
        JwtService jwtService = new JwtService(
                secret,
                "admin@nailstudio.cl",
                "seller@nailstudio.cl");

        assertEquals("ADMIN", jwtService.obtenerRol(account("admin@nailstudio.cl", "CLIENTE")));
        assertEquals("VENDEDOR", jwtService.obtenerRol(account("seller@nailstudio.cl", "CLIENTE")));
    }

    @Test
    void keepsPersistedRolesForAccountsNotInBootstrapLists() {
        String secret = Base64.getEncoder().encodeToString(new byte[32]);
        JwtService jwtService = new JwtService(secret, "admin@nailstudio.cl", "seller@nailstudio.cl");

        assertEquals("CLIENTE", jwtService.obtenerRol(account("customer@gmail.com", "CLIENTE")));
        assertEquals("ADMIN", jwtService.obtenerRol(account("admin@gmail.com", "ADMIN")));
    }

    private Cliente account(String email, String role) {
        Cliente cliente = new Cliente();
        cliente.setEmail(email);
        cliente.setRol(role);
        return cliente;
    }
}
