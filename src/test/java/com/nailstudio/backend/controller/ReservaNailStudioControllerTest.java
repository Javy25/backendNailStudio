package com.nailstudio.backend.controller;

import com.nailstudio.backend.model.ReservaNailStudio;
import com.nailstudio.backend.model.ServicioNailStudio;
import com.nailstudio.backend.repository.ClienteRepository;
import com.nailstudio.backend.repository.PromocionNailStudioRepository;
import com.nailstudio.backend.repository.ReservaNailStudioRepository;
import com.nailstudio.backend.repository.ServicioNailStudioRepository;
import com.nailstudio.backend.security.JwtService;
import com.nailstudio.backend.service.MercadoPagoPaymentService;
import com.nailstudio.backend.service.MercadoPagoPaymentService.MercadoPagoApiException;
import com.nailstudio.backend.service.MercadoPagoPaymentService.PaymentLink;
import com.nailstudio.backend.service.PaymentInstructionEmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReservaNailStudioController.class)
@AutoConfigureMockMvc(addFilters = false)
class ReservaNailStudioControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReservaNailStudioRepository reservations;

    @MockitoBean
    private ServicioNailStudioRepository services;

    @MockitoBean
    private PromocionNailStudioRepository promotions;

    @MockitoBean
    private ClienteRepository customers;

    @MockitoBean
    private MercadoPagoPaymentService mercadoPago;

    @MockitoBean
    private PaymentInstructionEmailService paymentInstructions;

    @MockitoBean
    private JwtService jwtService;

    @BeforeEach
    void configureCheckout() {
        when(mercadoPago.isMethodEnabled("mercadopago")).thenReturn(true);
        when(reservations.findByFecha(any(LocalDate.class))).thenReturn(List.of());

        ServicioNailStudio service = new ServicioNailStudio();
        service.setId("manicure-tradicional");
        service.setNombre("Manicure tradicional");
        service.setPrecio(18000);
        service.setDuracionMinutos(45);
        service.setEstado("Disponible");
        when(services.findById("manicure-tradicional")).thenReturn(Optional.of(service));
    }

    @Test
    void postReservationsReturnsCheckoutUrlFromPreference() throws Exception {
        when(mercadoPago.createPayment(any(ReservaNailStudio.class)))
                .thenReturn(new PaymentLink(
                        "https://www.mercadopago.cl/checkout/v1/redirect?pref_id=123",
                        "preference-123"));

        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.checkoutUrl")
                        .value("https://www.mercadopago.cl/checkout/v1/redirect?pref_id=123"));

        verify(mercadoPago).createPayment(any(ReservaNailStudio.class));
        verify(paymentInstructions).sendPaymentInstructions(any(ReservaNailStudio.class));
    }

    @Test
    void postReservationsReturnsControlledPaymentErrorWithoutCheckoutUrl() throws Exception {
        when(mercadoPago.createPayment(any(ReservaNailStudio.class)))
                .thenThrow(new MercadoPagoApiException(HttpStatus.BAD_GATEWAY,
                        "Mercado Pago no devolvió la URL de checkout de producción."));

        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson()))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message")
                        .value("Mercado Pago no devolvió la URL de checkout de producción."));
        verifyNoInteractions(paymentInstructions);
    }

    private String requestJson() {
        String date = LocalDate.now().plusDays(1).toString();
        return """
                {
                  "customer":{
                    "firstName":"Ana",
                    "lastName":"Pérez",
                    "email":"ana@example.com",
                    "phone":"+56912345678"
                  },
                  "appointment":{
                    "date":"%s",
                    "time":"11:30"
                  },
                  "items":[{"id":"manicure-tradicional"}],
                  "paymentMethod":"mercadopago"
                }
                """.formatted(date);
    }
}
