package com.nailstudio.backend.service;

import com.nailstudio.backend.model.ReservaNailStudio;
import com.nailstudio.backend.repository.ReservaNailStudioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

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
        if (!isCheckoutAvailable()) {
            return List.of();
        }
        return List.of(new AvailablePaymentMethod("mercadopago", "Mercado Pago Checkout Pro"));
    }

    public boolean isMethodEnabled(String method) {
        return method != null && enabledMethods.contains(method.trim().toLowerCase(Locale.ROOT));
    }

    public PaymentLink createPayment(ReservaNailStudio reservation) {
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
        Map<String, Object> preference = Map.of(
                "items", new Object[] { Map.of(
                        "id", reservation.getId(),
                        "title", "Reserva NailStudio " + reservation.getId(),
                        "quantity", 1,
                        "currency_id", "CLP",
                        "unit_price", BigDecimal.valueOf(reservation.getTotal())) },
                "payer", Map.of(
                        "name", reservation.getNombre(),
                        "surname", reservation.getApellido(),
                        "email", reservation.getEmail()),
                "external_reference", reservation.getId(),
                "notification_url", publicUrl + "/api/v1/payments/mercadopago/webhook",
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

        Map<?, ?> response = client.post()
                .uri("/checkout/preferences")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .header("X-Idempotency-Key", reservation.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .body(preference)
                .retrieve()
                .body(Map.class);
        if (response == null || !(response.get("id") instanceof String preferenceId)) {
            throw new IllegalStateException("Mercado Pago respondió sin el identificador de preferencia.");
        }
        String checkoutField = sandbox ? "sandbox_init_point" : "init_point";
        if (!(response.get(checkoutField) instanceof String checkoutUrl) || checkoutUrl.isBlank()) {
            throw new IllegalStateException("Mercado Pago respondió sin la URL de pago configurada.");
        }
        return new PaymentLink(checkoutUrl, preferenceId);
    }

    public void processPaymentNotification(String paymentId, String signature, String requestId) {
        ensureConfigured();
        if (!hasValidSignature(paymentId, signature, requestId)) {
            throw new InvalidWebhookSignatureException();
        }

        synchronizePayment(paymentId);
    }

    public String refreshPaymentStatus(String reservationId, String paymentId) {
        ReservaNailStudio reservation = reservations.findById(reservationId)
                .orElseThrow(() -> new IllegalArgumentException("No existe la reserva solicitada."));
        if (paymentId != null && !paymentId.isBlank()) {
            ensureConfigured();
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

        ReservaNailStudio reservation = reservations.findById(reservationId)
                .orElseThrow(() -> new IllegalArgumentException("No existe la reserva asociada al pago."));
        BigDecimal amount = new BigDecimal(payment.get("transaction_amount").toString());
        if (!"CLP".equals(currency) || amount.compareTo(BigDecimal.valueOf(reservation.getTotal())) != 0) {
            throw new IllegalStateException("El monto o la moneda del pago no coincide con la reserva.");
        }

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
        String manifest = "id:" + normalizedId + ";request-id:" + requestId + ";ts:" + timestamp + ";";
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8));
            byte[] received = HexFormat.of().parseHex(receivedHash);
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

    public static class InvalidWebhookSignatureException extends RuntimeException {
    }
}
