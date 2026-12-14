package com.nailstudio.backend.service;

import com.nailstudio.backend.model.ReservaNailStudio;
import com.nailstudio.backend.repository.ReservaNailStudioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.Optional;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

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
                "https://store.example.test",
                "mercadopago",
                15);

        assertTrue(service.hasValidSignature(paymentId, "ts=" + timestamp + ",v1=" + hash, requestId));
        assertFalse(service.hasValidSignature(paymentId, "ts=" + timestamp + ",v1=" + hash, "other-request"));
        assertFalse(service.hasValidSignature(paymentId, "ts=" + timestamp + ",v1=invalid", requestId));
    }

    @Test
    void createsSandboxPreferenceAndConfirmsPaymentFromMercadoPagoApi() {
        ReservaNailStudioRepository reservations = mock(ReservaNailStudioRepository.class);
        ReservaNailStudio reservation = new ReservaNailStudio();
        reservation.setId("reservation-uuid");
        reservation.setNombre("Ana");
        reservation.setApellido("Pérez");
        reservation.setEmail("customer@example.com");
        reservation.setTotal(18000);
        ReservaNailStudio paymentReservation = new ReservaNailStudio();
        paymentReservation.setId(reservation.getId());
        paymentReservation.setTotal(reservation.getTotal());
        ReservaNailStudio persistedReservation = new ReservaNailStudio();
        persistedReservation.setId(reservation.getId());
        persistedReservation.setTotal(reservation.getTotal());
        persistedReservation.setEstadoPago("Pagado");
        when(reservations.findById(reservation.getId()))
                .thenReturn(Optional.of(reservation), Optional.of(paymentReservation), Optional.of(persistedReservation));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.mercadopago.test/checkout/preferences"))
                .andExpect(method(POST))
                .andExpect(header("Authorization", "Bearer access-token"))
                .andExpect(jsonPath("$.external_reference").value("reservation-uuid"))
                .andRespond(withSuccess("""
                        {"id":"preference-123","sandbox_init_point":"https://sandbox.example/checkout"}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.mercadopago.test/v1/payments/12345"))
                .andExpect(method(GET))
                .andExpect(header("Authorization", "Bearer access-token"))
                .andRespond(withSuccess("""
                        {"external_reference":"reservation-uuid","status":"approved",
                         "currency_id":"CLP","transaction_amount":18000}
                        """, MediaType.APPLICATION_JSON));

        MercadoPagoPaymentService service = service(reservations, builder);
        var link = service.createPayment(reservation);
        assertEquals("https://sandbox.example/checkout", link.url());

        assertEquals("Pagado", service.refreshPaymentStatus(reservation.getId(), "12345"));
        verify(reservations).save(paymentReservation);
        server.verify();
    }

    @Test
    void rejectsPaymentWhenApiAmountDoesNotMatchReservation() {
        ReservaNailStudioRepository reservations = mock(ReservaNailStudioRepository.class);
        ReservaNailStudio reservation = new ReservaNailStudio();
        reservation.setId("reservation-uuid");
        reservation.setTotal(18000);
        when(reservations.findById(reservation.getId())).thenReturn(Optional.of(reservation));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.mercadopago.test/v1/payments/12345"))
                .andRespond(withSuccess("""
                        {"external_reference":"reservation-uuid","status":"approved",
                         "currency_id":"CLP","transaction_amount":1}
                        """, MediaType.APPLICATION_JSON));

        MercadoPagoPaymentService service = service(reservations, builder);
        assertThrows(IllegalStateException.class,
                () -> service.refreshPaymentStatus(reservation.getId(), "12345"));
        assertEquals("Pendiente", reservation.getEstadoPago());
        server.verify();
    }

    private MercadoPagoPaymentService service(
            ReservaNailStudioRepository reservations,
            RestClient.Builder builder) {
        return new MercadoPagoPaymentService(
                reservations,
                "access-token",
                "webhook-secret",
                "https://api.mercadopago.test",
                true,
                "https://backend.example.test",
                "https://store.example.test",
                "mercadopago",
                15,
                builder);
    }
}
