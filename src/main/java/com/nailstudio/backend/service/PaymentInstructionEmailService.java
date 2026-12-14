package com.nailstudio.backend.service;

import com.nailstudio.backend.model.ReservaNailStudio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Service
public class PaymentInstructionEmailService {

    private static final Logger LOGGER = LoggerFactory.getLogger(PaymentInstructionEmailService.class);
    private static final DateTimeFormatter APPOINTMENT_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JavaMailSender mailSender;
    private final String senderAddress;
    private final String smtpPassword;

    public PaymentInstructionEmailService(
            JavaMailSender mailSender,
            @Value("${app.mail.from:}") String senderAddress,
            @Value("${spring.mail.password:}") String smtpPassword) {
        this.mailSender = mailSender;
        this.senderAddress = senderAddress;
        this.smtpPassword = smtpPassword;
    }

    public void sendPaymentInstructions(ReservaNailStudio reservation) {
        if (senderAddress.isBlank() || smtpPassword.isBlank()) {
            LOGGER.warn("No se enviaron instrucciones de pago: el correo no está configurado.");
            return;
        }

        NumberFormat currency = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-CL"));
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(senderAddress);
        message.setTo(reservation.getEmail());
        message.setSubject("Completa el pago de tu hora en NailStudio");
        message.setText("""
                Hola %s %s:

                Tu hora fue reservada temporalmente para el %s a las %s.
                Reserva: %s
                Total a pagar: %s

                Continúa con el pago en Mercado Pago para confirmar tu reserva.
                La hora permanece reservada temporalmente hasta completar el pago.

                Si el pago no se completa, la reserva no quedará confirmada.

                NailStudio
                """.formatted(
                reservation.getNombre(),
                reservation.getApellido(),
                reservation.getFecha().format(APPOINTMENT_DATE_FORMAT),
                reservation.getHora(),
                reservation.getId(),
                currency.format(reservation.getTotal())));

        try {
            mailSender.send(message);
        } catch (MailException exception) {
            try {
                mailSender.send(message);
            } catch (MailException retryException) {
                LOGGER.warn("No se pudieron enviar las instrucciones de pago para la reserva {} ({}, {}).",
                        reservation.getId(),
                        exception.getClass().getSimpleName(),
                        retryException.getClass().getSimpleName());
            }
        }
    }
}
