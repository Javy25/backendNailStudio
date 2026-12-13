package com.nailstudio.backend.service;

import com.nailstudio.backend.model.ReservaNailStudio;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;

@Service
public class FlowPaymentService {

    private final String apiKey;
    private final String secretKey;
    private final String publicUrl;
    private final RestClient client;

    public FlowPaymentService(
            @Value("${flow.api-key:}") String apiKey,
            @Value("${flow.secret-key:}") String secretKey,
            @Value("${flow.api-url:https://sandbox.flow.cl/api}") String apiUrl,
            @Value("${nailstudio.public-url:}") String publicUrl) {
        this.apiKey = apiKey;
        this.secretKey = secretKey;
        this.publicUrl = publicUrl == null ? "" : publicUrl.replaceAll("/+$", "");
        this.client = RestClient.builder().baseUrl(apiUrl).build();
    }

    public PaymentLink createPayment(ReservaNailStudio reservation) {
        ensureConfigured();
        if (publicUrl.isBlank()) {
            throw new FlowNotConfiguredException("NAILSTUDIO_PUBLIC_URL debe apuntar a la URL pública del backend.");
        }

        Map<String, String> parameters = new TreeMap<>();
        parameters.put("apiKey", apiKey);
        parameters.put("commerceOrder", reservation.getId());
        parameters.put("subject", "Reserva NailStudio " + reservation.getId());
        parameters.put("currency", "CLP");
        parameters.put("amount", reservation.getTotal().toString());
        parameters.put("email", reservation.getEmail());
        parameters.put("urlConfirmation", publicUrl + "/api/v1/payments/flow/confirmation");
        parameters.put("urlReturn", publicUrl + "/api/v1/payments/flow/return?reservationId=" + reservation.getId());
        parameters.put("timeout", "1800");
        parameters.put("s", signature(parameters));

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        parameters.forEach(form::add);
        Map<?, ?> response = client.post()
                .uri("/payment/create")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);
        if (response == null || !(response.get("url") instanceof String url)
                || !(response.get("token") instanceof String token)) {
            throw new IllegalStateException("Flow respondió sin URL o token de pago.");
        }
        Object flowOrder = response.get("flowOrder");
        return new PaymentLink(url, token, flowOrder == null ? "" : flowOrder.toString());
    }

    public int getStatus(String token) {
        ensureConfigured();
        Map<String, String> parameters = new TreeMap<>();
        parameters.put("apiKey", apiKey);
        parameters.put("token", token);
        parameters.put("s", signature(parameters));
        String uri = UriComponentsBuilder.fromPath("/payment/getStatus")
                .queryParam("apiKey", apiKey)
                .queryParam("token", token)
                .queryParam("s", parameters.get("s"))
                .build()
                .encode()
                .toUriString();
        Map<?, ?> response = client.get().uri(uri).retrieve().body(Map.class);
        Object status = response == null ? null : response.get("status");
        if (!(status instanceof Number number)) {
            throw new IllegalStateException("Flow respondió con un estado de pago inválido.");
        }
        return number.intValue();
    }

    private String signature(Map<String, String> parameters) {
        try {
            StringBuilder payload = new StringBuilder();
            new TreeMap<>(parameters).forEach((key, value) -> {
                if (!"s".equals(key)) {
                    payload.append(key).append(value);
                }
            });
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("No fue posible firmar la solicitud a Flow.", exception);
        }
    }

    private void ensureConfigured() {
        if (apiKey.isBlank() || secretKey.isBlank()) {
            throw new FlowNotConfiguredException("Configura FLOW_API_KEY y FLOW_SECRET_KEY para habilitar pagos.");
        }
    }

    public record PaymentLink(String url, String token, String flowOrder) {
    }

    public static class FlowNotConfiguredException extends RuntimeException {
        public FlowNotConfiguredException(String message) {
            super(message);
        }
    }
}
