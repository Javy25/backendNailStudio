package com.nailstudio.backend.service;

import com.nailstudio.backend.model.ReservaNailStudio;
import com.nailstudio.backend.repository.ReservaNailStudioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MercadoPagoPaymentService {

    private static final Logger logger = LoggerFactory.getLogger(MercadoPagoPaymentService.class);

    private final String accessToken;
    private final String webhookSecret;
    private final String publicUrl;
    private final String frontendUrl;
    private final boolean sandbox;
    private final int reservationHoldMinutes;
    private final Set<String> enabledMethods;
    private final RestClient client;
    private final ReservaNailStudioRepository reservations;

    @Autowired
    public MercadoPagoPaymentService(
            ReservaNailStudioRepository reservations,
            @Value("${mercadopago.access-token:}") String accessToken,
            @Value("${mercadopago.webhook-secret:}") String webhookSecret,
            @Value("${mercadopago.api-url:https://api.mercadopago.com}") String apiUrl,
            @Value("${mercadopago.sandbox:true}") boolean sandbox,
            @Value("${nailstudio.public-url:}") String publicUrl,
            @Value("${nailstudio.frontend-url:}") String frontendUrl,
            @Value("${nailstudio.payments.enabled-methods:mercadopago}") String enabledMethods,
            @Value("${nailstudio.payments.reservation-hold-minutes:15}") int reservationHoldMinutes) {
        this(reservations, accessToken, webhookSecret, apiUrl, sandbox, publicUrl, frontendUrl,
                enabledMethods, reservationHoldMinutes, RestClient.builder());
    }

    MercadoPagoPaymentService(
            ReservaNailStudioRepository reservations,
            String accessToken,
            String webhookSecret,
            String apiUrl,
            boolean sandbox,
            String publicUrl,
            String frontendUrl,
            String enabledMethods,
            int reservationHoldMinutes,
            RestClient.Builder clientBuilder) {
        this.reservations = reservations;
        this.accessToken = accessToken;
        this.webhookSecret = webhookSecret;
        this.sandbox = sandbox;
        this.reservationHoldMinutes = Math.max(1, reservationHoldMinutes);
        this.publicUrl = trimTrailingSlashes(publicUrl);
        this.frontendUrl = trimTrailingSlashes(frontendUrl);
        this.enabledMethods = Arrays.stream(enabledMethods.split(","))
                .map(String::trim)
                .map(method -> method.toLowerCase(Locale.ROOT))
                .filter(method -> !method.isBlank())
                .collect(Collectors.toUnmodifiableSet());
        this.client = clientBuilder.baseUrl(apiUrl).build();
    }

    public List<AvailablePaymentMethod> availableMethods() {
        // Solo se anuncia Mercado Pago cuando están configurados el token, el
        // webhook, el backend HTTPS y el frontend que recibe el retorno.
        if (!isCheckoutAvailable()) {
            return List.of();
        }
        return List.of(new AvailablePaymentMethod("mercadopago", "Mercado Pago Checkout Pro"));
    }

    public boolean isMethodEnabled(String method) {
        return method != null && enabledMethods.contains(method.trim().toLowerCase(Locale.ROOT));
    }

    public PaymentLink createPayment(ReservaNailStudio reservation) {
        // El frontend solo recibe una URL de pago. Los datos sensibles de la
        // tarjeta se ingresan después en la página segura de Mercado Pago.
        if (!isMethodEnabled("mercadopago")) {
            throw new MercadoPagoNotConfiguredException("Mercado Pago no está habilitado para este checkout.");
        }
        ensureConfigured();
        if (!publicUrl.startsWith("https://") || frontendUrl.isBlank()) {
            throw new MercadoPagoNotConfiguredException(
                    "NAILSTUDIO_PUBLIC_URL debe ser HTTPS y NAILSTUDIO_FRONTEND_URL debe apuntar a la tienda.");
        }

        OffsetDateTime startsAt = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime expiresAt = startsAt.plusMinutes(reservationHoldMinutes);

        // Esta preferencia describe el pago que Mercado Pago debe mostrar.
        // El monto se toma de la reserva guardada en el backend, no del frontend.
        Map<String, Object> preference = Map.of(
                "items", new Object[] { Map.of(
                        "id", reservation.getId(),
                        "title", "Reserva NailStudio " + reservation.getId(),
                        "quantity", 1,
                        "currency_id", "CLP",
                        "unit_price", BigDecimal.valueOf(reservation.getTotal())) },
                // Datos básicos para precargar el checkout. Nunca se reciben ni
                // se guardan aquí datos de tarjeta, CVV o fecha de vencimiento.
                "payer", Map.of(
                        "name", reservation.getNombre(),
                        "surname", reservation.getApellido(),
                        "email", reservation.getEmail()),
                // La referencia permite relacionar el pago con esta reserva.
                "external_reference", reservation.getId(),
                // Mercado Pago notificará el resultado a este webhook.
                "notification_url", publicUrl + "/api/v1/payments/mercadopago/webhook",
                // Después del pago, Mercado Pago devuelve al usuario al frontend.
                "back_urls", Map.of(
                        "success", frontendUrl + "/checkout/success/" + reservation.getId(),
                        "pending", frontendUrl + "/checkout/pending/" + reservation.getId(),
                        "failure", frontendUrl + "/checkout/failure/" + reservation.getId()),
                "auto_return", "approved",
                "expires", true,
                "expiration_date_from", startsAt
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX")),
                "expiration_date_to", expiresAt
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX")));

        // Se solicita a Mercado Pago una preferencia de Checkout Pro.
        // El Access Token se usa solo en el backend y nunca se envía al navegador.
        Map<?, ?> response;
        try {
            response = client.post()
                    .uri("/checkout/preferences")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    // La clave evita crear preferencias duplicadas para la misma reserva.
                    .header("X-Idempotency-Key", reservation.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(preference)
                    .retrieve()
                    .body(Map.class);
        } catch (RestClientResponseException exception) {
            HttpStatusCode statusCode = exception.getStatusCode();
            logger.warn("Mercado Pago respondió con HTTP {} al crear la preferencia.",
                    statusCode.value());
            throw new MercadoPagoApiException(statusCode,
                    "Mercado Pago rechazó la solicitud de pago (HTTP "
                            + statusCode.value() + ").");
        } catch (RestClientException exception) {
            logger.warn("No fue posible conectar con Mercado Pago al crear la preferencia ({}).",
                    exception.getClass().getSimpleName());
            throw new MercadoPagoApiException(HttpStatus.BAD_GATEWAY,
                    "No fue posible conectar con Mercado Pago.");
        }
        if (response == null || !(response.get("id") instanceof String preferenceId)) {
            throw new MercadoPagoApiException(HttpStatus.BAD_GATEWAY,
                    "Mercado Pago no devolvió el identificador de la preferencia.");
        }

        // En sandbox se usa el enlace de prueba; en producción se usa init_point.
        String checkoutField = sandbox ? "sandbox_init_point" : "init_point";
        Object rawCheckoutUrl = response.get(checkoutField);
        String checkoutUrl;
        if (!(rawCheckoutUrl instanceof String primaryUrl) || primaryUrl.isBlank()) {
            if (sandbox) {
                throw new MercadoPagoApiException(HttpStatus.BAD_GATEWAY,
                        "Mercado Pago no devolvió la URL de checkout de sandbox.");
            }
            Object fallbackUrl = response.get("sandbox_init_point");
            if (!(fallbackUrl instanceof String fallbackCheckoutUrl) || fallbackCheckoutUrl.isBlank()) {
                String environment = sandbox ? "sandbox" : "producción";
                throw new MercadoPagoApiException(HttpStatus.BAD_GATEWAY,
                        "Mercado Pago no devolvió la URL de checkout de " + environment + ".");
            }
            checkoutUrl = fallbackCheckoutUrl;
        } else {
            checkoutUrl = primaryUrl;
        }
        // El frontend redirige al usuario a esta URL para ingresar la tarjeta.
        return new PaymentLink(checkoutUrl, preferenceId);
    }

    public void processPaymentNotification(String paymentId, String signature, String requestId) {
        ensureConfigured();
        // Mercado Pago firma cada notificación. Si la firma no coincide, no se
        // acepta el webhook aunque el cuerpo parezca válido.
        if (!hasValidSignature(paymentId, signature, requestId)) {
            throw new InvalidWebhookSignatureException();
        }

        // Se consulta el pago directamente a Mercado Pago antes de modificar la reserva.
        synchronizePayment(paymentId);
    }

    public String refreshPaymentStatus(String reservationId, String paymentId) {
        ReservaNailStudio reservation = reservations.findById(reservationId)
                .orElseThrow(() -> new IllegalArgumentException("No existe la reserva solicitada."));
        if (paymentId != null && !paymentId.isBlank()) {
            ensureConfigured();
            // La consulta opcional permite confirmar el estado desde el servidor,
            // en lugar de confiar en parámetros que el navegador podría modificar.
            Map<?, ?> payment = fetchPayment(paymentId);
            applyPayment(payment, reservationId);
            return reservations.findById(reservationId)
                    .map(ReservaNailStudio::getEstadoPago)
                    .orElseThrow(() -> new IllegalArgumentException("No existe la reserva solicitada."));
        }
        return reservation.getEstadoPago();
    }

    private void synchronizePayment(String paymentId) {
        applyPayment(fetchPayment(paymentId), null);
    }

    private Map<?, ?> fetchPayment(String paymentId) {
        // Se consulta el pago por su ID con el Access Token del backend.
        Map<?, ?> payment = client.get()
                .uri("/v1/payments/{id}", paymentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .body(Map.class);
        if (payment == null) {
            throw new IllegalStateException("Mercado Pago respondió sin datos de pago.");
        }
        return payment;
    }

    private void applyPayment(Map<?, ?> payment, String expectedReservationId) {
        // Se exige la información mínima necesaria para validar el pago.
        if (payment == null
                || !(payment.get("external_reference") instanceof String reservationId)
                || !(payment.get("status") instanceof String status)
                || !(payment.get("currency_id") instanceof String currency)
                || payment.get("transaction_amount") == null) {
            throw new IllegalStateException("Mercado Pago respondió con datos de pago incompletos.");
        }
        if (expectedReservationId != null && !expectedReservationId.equals(reservationId)) {
            throw new IllegalArgumentException("El pago no corresponde a la reserva solicitada.");
        }

        // external_reference contiene el ID de la reserva creado por el backend.
        ReservaNailStudio reservation = reservations.findById(reservationId)
                .orElseThrow(() -> new IllegalArgumentException("No existe la reserva asociada al pago."));
        BigDecimal amount = new BigDecimal(payment.get("transaction_amount").toString());

        // No basta con que Mercado Pago diga que aprobó el pago: el monto debe
        // coincidir exactamente con el total de la reserva y la moneda debe ser CLP.
        if (!"CLP".equals(currency) || amount.compareTo(BigDecimal.valueOf(reservation.getTotal())) != 0) {
            throw new IllegalStateException("El monto o la moneda del pago no coincide con la reserva.");
        }

        // El estado de Mercado Pago se transforma al estado interno de NailStudio.
        switch (status.toLowerCase(Locale.ROOT)) {
            case "approved" -> setPaymentStatus(reservation, "Pagado");
            case "rejected", "cancelled" -> setPaymentStatus(reservation, "Rechazado");
            case "refunded" -> reservation.setEstadoPago("Reembolsado");
            case "charged_back" -> reservation.setEstadoPago("Contracargo");
            default -> {
                setPaymentStatus(reservation, "Pendiente");
            }
        }
        reservations.save(reservation);
    }

    private void setPaymentStatus(ReservaNailStudio reservation, String status) {
        // Una notificación tardía no debe cambiar un pago aprobado a pendiente
        // o rechazado. Tampoco se sobrescriben reembolsos o contracargos.
        if (!List.of("Reembolsado", "Contracargo").contains(reservation.getEstadoPago())) {
            if (!"Pagado".equals(reservation.getEstadoPago()) || "Pagado".equals(status)) {
                reservation.setEstadoPago(status);
            }
        }
    }

    boolean hasValidSignature(String paymentId, String signature, String requestId) {
        if (webhookSecret.isBlank() || paymentId == null || paymentId.isBlank()
                || signature == null || requestId == null || requestId.isBlank()) {
            return false;
        }
        String timestamp = null;
        String receivedHash = null;
        for (String part : signature.split(",")) {
            String[] entry = part.trim().split("=", 2);
            if (entry.length == 2 && "ts".equals(entry[0])) {
                timestamp = entry[1];
            } else if (entry.length == 2 && "v1".equals(entry[0])) {
                receivedHash = entry[1];
            }
        }
        if (timestamp == null || receivedHash == null) {
            return false;
        }

        String normalizedId = isUuid(paymentId) ? paymentId.toLowerCase(Locale.ROOT) : paymentId;

        // Mercado Pago firma este texto con HMAC-SHA256. El webhook debe
        // reconstruir exactamente el mismo mensaje para comprobar la autenticidad.
        String manifest = "id:" + normalizedId + ";request-id:" + requestId + ";ts:" + timestamp + ";";
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8));
            byte[] received = HexFormat.of().parseHex(receivedHash);
            // La comparación segura evita revelar qué parte de la firma difiere.
            return MessageDigest.isEqual(expected, received);
        } catch (IllegalArgumentException exception) {
            return false;
        } catch (Exception exception) {
            throw new IllegalStateException("No fue posible verificar la firma de Mercado Pago.", exception);
        }
    }

    private void ensureConfigured() {
        if (accessToken.isBlank() || webhookSecret.isBlank()) {
            throw new MercadoPagoNotConfiguredException(
                    "Configura MERCADOPAGO_ACCESS_TOKEN y MERCADOPAGO_WEBHOOK_SECRET para habilitar pagos.");
        }
    }

    private boolean isCheckoutAvailable() {
        // Esta combinación determina si el frontend puede ofrecer el método
        // "mercadopago" como una opción de pago válida.
        return isMethodEnabled("mercadopago")
                && !accessToken.isBlank()
                && !webhookSecret.isBlank()
                && publicUrl.startsWith("https://")
                && !frontendUrl.isBlank();
    }

    private boolean isUuid(String value) {
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static String trimTrailingSlashes(String value) {
        return value == null ? "" : value.replaceAll("/+$", "");
    }

    public record PaymentLink(String url, String preferenceId) {
    }

    public record AvailablePaymentMethod(String id, String name) {
    }

    public static class MercadoPagoNotConfiguredException extends RuntimeException {
        public MercadoPagoNotConfiguredException(String message) {
            super(message);
        }
    }

    public static class MercadoPagoApiException extends RuntimeException {
        private final HttpStatusCode statusCode;

        public MercadoPagoApiException(HttpStatusCode statusCode, String message) {
            super(message);
            this.statusCode = statusCode;
        }

        public HttpStatusCode getStatusCode() {
            return statusCode;
        }
    }

    public static class InvalidWebhookSignatureException extends RuntimeException {
    }
}
