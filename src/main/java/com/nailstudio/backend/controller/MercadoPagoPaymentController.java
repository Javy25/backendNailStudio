package com.nailstudio.backend.controller;

import com.nailstudio.backend.service.MercadoPagoPaymentService;
import com.nailstudio.backend.service.MercadoPagoPaymentService.InvalidWebhookSignatureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments/mercadopago")
public class MercadoPagoPaymentController {

    private final MercadoPagoPaymentService mercadoPago;

    public MercadoPagoPaymentController(MercadoPagoPaymentService mercadoPago) {
        this.mercadoPago = mercadoPago;
    }

    @PostMapping("/webhook")
    public ResponseEntity<Void> webhook(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String topic,
            @RequestParam(name = "data.id", required = false) String queryPaymentId,
            @RequestHeader(name = "x-signature", required = false) String signature,
            @RequestHeader(name = "x-request-id", required = false) String requestId,
            @RequestBody(required = false) Map<String, Object> body) {
        String notificationType = firstNonBlank(type, topic, bodyString(body, "type"));
        if (!"payment".equals(notificationType)) {
            return ResponseEntity.ok().build();
        }

        String paymentId = firstNonBlank(queryPaymentId, bodyString(bodyMap(body, "data"), "id"));
        if (paymentId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La notificación no incluye el pago.");
        }
        try {
            mercadoPago.processPaymentNotification(paymentId, signature, requestId);
        } catch (InvalidWebhookSignatureException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Firma de notificación inválida.");
        }
        return ResponseEntity.ok().build();
    }

    private static String bodyString(Map<String, Object> body, String key) {
        Object value = body == null ? null : body.get(key);
        return value == null ? null : value.toString();
    }

    private static Map<String, Object> bodyMap(Map<String, Object> body, String key) {
        Object value = body == null ? null : body.get(key);
        if (!(value instanceof Map<?, ?> map)) {
            return null;
        }
        return map.entrySet().stream().collect(
                java.util.stream.Collectors.toMap(
                        entry -> entry.getKey().toString(),
                        Map.Entry::getValue));
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
