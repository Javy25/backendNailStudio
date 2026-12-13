package com.nailstudio.backend.controller;

import com.nailstudio.backend.model.MensajeContactoNailStudio;
import com.nailstudio.backend.repository.MensajeContactoNailStudioRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@RestController
public class ContactoController {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Z0-9!#$%&'*+/=?^_`{|}~-]+(?:\\.[A-Z0-9!#$%&'*+/=?^_`{|}~-]+)*@[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?(?:\\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)+$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PHONE_PATTERN = Pattern.compile("[0-9+() -]+");

    private final MensajeContactoNailStudioRepository messages;

    public ContactoController(MensajeContactoNailStudioRepository messages) {
        this.messages = messages;
    }

    @PostMapping({"/api/contacto", "/api/v1/contacto"})
    public ResponseEntity<?> create(@RequestBody ContactRequest request) {
        String validationError = validate(request);
        if (validationError != null) {
            return ResponseEntity.badRequest().body(Map.of("message", validationError));
        }

        MensajeContactoNailStudio message = new MensajeContactoNailStudio();
        message.setNombre(request.name().trim());
        message.setCorreo(request.email().trim().toLowerCase(Locale.ROOT));
        message.setTelefono(request.phone().trim());
        message.setAsunto(request.subject().trim());
        message.setMensaje(request.message().trim());
        message.setFechaCreacion(LocalDateTime.now());
        MensajeContactoNailStudio saved = messages.save(message);
        return ResponseEntity.status(HttpStatus.CREATED).body(new ContactResponse(
                String.valueOf(saved.getId()), "Recibido", saved.getFechaCreacion()));
    }

    @GetMapping("/api/v1/contacto")
    public List<ContactMessage> list() {
        return messages.findAll().stream()
                .map(message -> new ContactMessage(
                        String.valueOf(message.getId()),
                        message.getNombre(),
                        message.getCorreo(),
                        message.getTelefono(),
                        message.getAsunto(),
                        message.getMensaje(),
                        message.getFechaCreacion()))
                .toList();
    }

    private String validate(ContactRequest request) {
        if (request == null) {
            return "Completa los datos de contacto.";
        }
        if (request.name() == null || request.name().trim().length() < 2
                || request.name().trim().length() > 150) {
            return "El nombre es obligatorio y debe tener entre 2 y 150 caracteres.";
        }
        if (request.email() == null || request.email().trim().length() > 254
                || !EMAIL_PATTERN.matcher(request.email().trim()).matches()) {
            return "Ingresa un correo electrónico válido de hasta 254 caracteres.";
        }
        if (request.phone() == null || request.phone().trim().length() < 8
                || request.phone().trim().length() > 20
                || !PHONE_PATTERN.matcher(request.phone().trim()).matches()) {
            return "El teléfono debe tener entre 8 y 20 caracteres válidos.";
        }
        if (request.subject() == null || request.subject().trim().isEmpty()
                || request.subject().trim().length() > 100) {
            return "El asunto es obligatorio y no puede superar 100 caracteres.";
        }
        if (request.message() == null || request.message().trim().length() < 10
                || request.message().trim().length() > 2000) {
            return "El mensaje debe tener entre 10 y 2000 caracteres.";
        }
        return null;
    }

    public record ContactRequest(String name, String email, String phone, String subject, String message) {
    }

    public record ContactResponse(String id, String status, LocalDateTime submittedAt) {
    }

    public record ContactMessage(
            String id,
            String name,
            String email,
            String phone,
            String subject,
            String message,
            LocalDateTime submittedAt) {
    }
}
