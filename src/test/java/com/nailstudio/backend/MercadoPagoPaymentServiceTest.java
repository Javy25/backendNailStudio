package com.nailstudio.backend.service;

import com.nailstudio.backend.repository.ReservaNailStudioRepository;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class MercadoPagoPaymentServiceTest {

    @Test
    void verifiesMercadoPagoWebhookSignatureAndRejectsTamperedValues() throws Exception {
        String secret = "webhook-secret";
        String paymentId = "123456789";
        String requestId = "request-123";
        String timestamp = "1700000000";
        String manifest = "id:" + paymentId + ";request-id:" + requestId + ";ts:" + timestamp + ";";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String hash = HexFormat.of().formatHex(mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8)));

        MercadoPagoPaymentService service = new MercadoPagoPaymentService(
                mock(ReservaNailStudioRepository.class),
                "access-token",
                secret,
                "https://api.mercadopago.com",
                true,
                "https://backend.example.test",
                "https://store.example.test");

        assertTrue(service.hasValidSignature(paymentId, "ts=" + timestamp + ",v1=" + hash, requestId));
        assertFalse(service.hasValidSignature(paymentId, "ts=" + timestamp + ",v1=" + hash, "other-request"));
        assertFalse(service.hasValidSignature(paymentId, "ts=" + timestamp + ",v1=invalid", requestId));
    }
}
