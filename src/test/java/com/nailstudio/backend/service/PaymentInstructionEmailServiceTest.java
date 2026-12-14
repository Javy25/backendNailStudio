package com.nailstudio.backend.service;

import com.nailstudio.backend.model.ReservaNailStudio;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class PaymentInstructionEmailServiceTest {

    @Test
    void sendsPaymentInstructionsWithClientAppointmentAndTotal() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        PaymentInstructionEmailService service =
                new PaymentInstructionEmailService(mailSender, "nailsstudio426@gmail.com", "smtp-password");

        ReservaNailStudio reservation = new ReservaNailStudio();
        reservation.setId("reservation-123");
        reservation.setNombre("Ana");
        reservation.setApellido("Perez");
        reservation.setEmail("cliente@example.com");
        reservation.setFecha(LocalDate.of(2026, 12, 20));
        reservation.setHora(LocalTime.of(11, 30));
        reservation.setSubtotal(18000);
        reservation.setDescuento(2000);
        reservation.setTotal(16000);

        service.sendPaymentInstructions(reservation);

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        SimpleMailMessage message = captor.getValue();
        assertEquals("cliente@example.com", message.getTo()[0]);
        assertEquals("Completa el pago de tu hora en NailStudio", message.getSubject());
        assertTrue(message.getText().contains("20/12/2026"));
        assertTrue(message.getText().contains("11:30"));
        assertTrue(message.getText().contains("reservation-123"));
    }
}
