package com.nailstudio.backend.service;

import com.nailstudio.backend.model.Cliente;
import com.nailstudio.backend.repository.ClienteRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** Gestiona el registro y autenticación de clientes de la tienda. */
@Service
public class ClienteService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Z0-9!#$%&'*+/=?^_`{|}~-]+(?:\\.[A-Z0-9!#$%&'*+/=?^_`{|}~-]+)*@[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?(?:\\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)+$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PHONE_PATTERN = Pattern.compile("[0-9+() -]+");
    private static final Pattern RUN_PATTERN = Pattern.compile("^[0-9]{7,8}-[0-9Kk]$");
    private static final String REGION = "Región Metropolitana de Santiago";
    private static final Set<String> COMMUNES = Set.of(
            "La Florida", "Macul", "Peñalolén", "San Joaquín", "La Granja",
            "Puente Alto", "San José de Maipo");

    private final ClienteRepository repo;
    private final PasswordEncoder passwordEncoder;

    public ClienteService(ClienteRepository repo, PasswordEncoder passwordEncoder) {
        this.repo = repo;
        this.passwordEncoder = passwordEncoder;
    }

    /** Registra cuentas nuevas con la contraseña cifrada mediante BCrypt. */
    public Cliente register(Cliente c) {
        validateRegistration(c);
        c.setNombreCompleto(c.getNombreCompleto().trim());
        c.setEmail(c.getEmail().trim().toLowerCase(Locale.ROOT));
        c.setNumero(c.getNumero().trim());
        c.setRun(normalizeRun(c.getRun()));
        c.setDireccion(c.getDireccion().trim());
        c.setRegion(REGION);
        c.setComuna(COMMUNES.stream()
                .filter(commune -> commune.equalsIgnoreCase(c.getComuna().trim()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("La comuna no pertenece a la cobertura del servicio.")));
        if (repo.existsByEmailIgnoreCase(c.getEmail())) {
            throw new IllegalArgumentException("Ya existe una cuenta con ese correo.");
        }
        c.setRol("CLIENTE");
        c.setEstado("Activo");
        c.setContrasena(passwordEncoder.encode(c.getContrasena()));
        return repo.save(c);
    }

    private void validateRegistration(Cliente customer) {
        if (customer == null) {
            throw new IllegalArgumentException("Completa los datos de registro.");
        }
        String name = customer.getNombreCompleto();
        if (name == null || name.trim().length() < 2 || name.trim().length() > 150) {
            throw new IllegalArgumentException("El nombre completo es obligatorio y debe tener entre 2 y 150 caracteres.");
        }

        String email = customer.getEmail();
        if (email == null || email.isBlank() || email.trim().length() > 254
                || !EMAIL_PATTERN.matcher(email.trim()).matches()) {
            throw new IllegalArgumentException("Ingresa un correo válido de hasta 254 caracteres.");
        }
        String domain = email.trim().substring(email.trim().lastIndexOf('@') + 1).toLowerCase(Locale.ROOT);
        if (!Set.of("duoc.cl", "profesor.duoc.cl", "gmail.com").contains(domain)) {
            throw new IllegalArgumentException("Solo se permiten correos @duoc.cl, @profesor.duoc.cl o @gmail.com.");
        }

        String password = customer.getContrasena();
        if (password == null || password.length() < 4 || password.length() > 10) {
            throw new IllegalArgumentException("La contraseña es obligatoria y debe tener entre 4 y 10 caracteres.");
        }

        String phone = customer.getNumero();
        if (phone == null || phone.trim().length() < 8 || phone.trim().length() > 20
                || !PHONE_PATTERN.matcher(phone.trim()).matches()) {
            throw new IllegalArgumentException("El teléfono debe tener entre 8 y 20 caracteres válidos.");
        }

        if (customer.getRun() != null && !customer.getRun().isBlank()
                && !isValidRun(customer.getRun().trim())) {
            throw new IllegalArgumentException("El RUN no tiene un formato o dígito verificador válido.");
        }

        LocalDate birthDate = customer.getFechaNacimiento();
        if (birthDate != null && (birthDate.isAfter(LocalDate.now())
                || birthDate.isBefore(LocalDate.now().minusYears(120)))) {
            throw new IllegalArgumentException("La fecha de nacimiento debe estar dentro de los últimos 120 años y no ser futura.");
        }

        String address = customer.getDireccion();
        if (address == null || address.trim().length() < 5 || address.trim().length() > 255) {
            throw new IllegalArgumentException("La dirección es obligatoria y debe tener entre 5 y 255 caracteres.");
        }
        if (customer.getRegion() == null || !REGION.equalsIgnoreCase(customer.getRegion().trim())) {
            throw new IllegalArgumentException("La región seleccionada no está disponible para este servicio.");
        }
        if (customer.getComuna() == null || customer.getComuna().isBlank()
                || COMMUNES.stream().noneMatch(commune -> commune.equalsIgnoreCase(customer.getComuna().trim()))) {
            throw new IllegalArgumentException("Selecciona una comuna cercana a La Florida.");
        }
    }

    private String normalizeRun(String run) {
        return run == null || run.isBlank() ? null : run.trim().toUpperCase(Locale.ROOT);
    }

    private boolean isValidRun(String run) {
        if (!RUN_PATTERN.matcher(run).matches()) {
            return false;
        }
        String[] parts = run.toUpperCase(Locale.ROOT).split("-");
        String digits = parts[0];
        int multiplier = 2;
        int sum = 0;
        for (int index = digits.length() - 1; index >= 0; index--) {
            sum += Character.getNumericValue(digits.charAt(index)) * multiplier;
            multiplier = multiplier == 7 ? 2 : multiplier + 1;
        }
        int checkValue = 11 - (sum % 11);
        String expected = checkValue == 11 ? "0" : checkValue == 10 ? "K" : String.valueOf(checkValue);
        return expected.equals(parts[1]);
    }

    /** Comprueba que exista el correo y que la contraseña recibida coincida. */
    public Optional<Cliente> login(String email, String contrasena) {
        if (email == null || email.isBlank() || contrasena == null) {
            return Optional.empty();
        }
        Optional<Cliente> clienteOpt = repo.findByEmail(email.trim().toLowerCase());

        if (clienteOpt.isEmpty()) {
            return Optional.empty();
        }

        Cliente cliente = clienteOpt.get();
        if (cliente.getEstado() != null && !"Activo".equalsIgnoreCase(cliente.getEstado())) {
            return Optional.empty();
        }
        String contrasenaGuardada = cliente.getContrasena();
        return contrasenaGuardada != null && passwordEncoder.matches(contrasena, contrasenaGuardada)
                ? Optional.of(cliente)
                : Optional.empty();
    }

    public Cliente save(Cliente customer) {
        return repo.save(customer);
    }
}
