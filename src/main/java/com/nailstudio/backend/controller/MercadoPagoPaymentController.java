package com.nailstudio.backend.controller;

import com.nailstudio.backend.service.MercadoPagoPaymentService;
import com.nailstudio.backend.service.MercadoPagoPaymentService.InvalidWebhookSignatureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments")
public class MercadoPagoPaymentController {

    private final MercadoPagoPaymentService mercadoPago;

    public MercadoPagoPaymentController(MercadoPagoPaymentService mercadoPago) {
        this.mercadoPago = mercadoPago;
    }

    @GetMapping("/methods")
    public java.util.List<MercadoPagoPaymentService.AvailablePaymentMethod> availableMethods() {
        return mercadoPago.availableMethods();
    }

    @GetMapping("/mercadopago/status/{reservationId}")
    public ResponseEntity<?> paymentStatus(
            @PathVariable String reservationId,
            @RequestParam(required = false, name = "payment_id") String paymentId) {
        try {
            String status = mercadoPago.refreshPaymentStatus(reservationId, paymentId);
            return ResponseEntity.ok(new PaymentStatusResponse(reservationId, status));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.notFound().build();
        } catch (RestClientException exception) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("message", "No fue posible consultar el estado del pago. Intenta nuevamente."));
        }
    }

    @PostMapping("/mercadopago/webhook")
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
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "No fue posible verificar el pago con Mercado Pago.");
        }
        return ResponseEntity.ok().build();
    }

    public record PaymentStatusResponse(String reservationId, String paymentStatus) {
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
