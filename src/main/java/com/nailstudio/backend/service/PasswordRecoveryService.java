package com.nailstudio.backend.service;

import com.nailstudio.backend.model.Cliente;
import com.nailstudio.backend.model.PasswordResetToken;
import com.nailstudio.backend.repository.ClienteRepository;
import com.nailstudio.backend.repository.PasswordResetTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class PasswordRecoveryService {

    private static final Logger LOGGER = LoggerFactory.getLogger(PasswordRecoveryService.class);
    private static final int PASSWORD_MIN_LENGTH = 4;
    private static final int PASSWORD_MAX_LENGTH = 10;
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Z0-9!#$%&'*+/=?^_`{|}~-]+(?:\\.[A-Z0-9!#$%&'*+/=?^_`{|}~-]+)*@[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?(?:\\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)+$",
            Pattern.CASE_INSENSITIVE);

    private final ClienteRepository customers;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordEncoder passwordEncoder;
    private final ObjectProvider<JavaMailSender> mailSenders;
    private final SecureRandom secureRandom = new SecureRandom();
    private final String senderAddress;
    private final String smtpPassword;
    private final String frontendUrl;
    private final long expirationMinutes;

    public PasswordRecoveryService(
            ClienteRepository customers,
            PasswordResetTokenRepository resetTokens,
            PasswordEncoder passwordEncoder,
            ObjectProvider<JavaMailSender> mailSenders,
            @Value("${app.mail.from:}") String senderAddress,
            @Value("${spring.mail.password:}") String smtpPassword,
            @Value("${nailstudio.frontend-url:}") String frontendUrl,
            @Value("${app.password-reset.expiration-minutes:30}") long expirationMinutes) {
        this.customers = customers;
        this.resetTokens = resetTokens;
        this.passwordEncoder = passwordEncoder;
        this.mailSenders = mailSenders;
        this.senderAddress = senderAddress;
        this.smtpPassword = smtpPassword;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
        this.expirationMinutes = expirationMinutes;
    }

    @Transactional
    public void requestReset(String email) {
        if (email == null || email.isBlank() || email.trim().length() > 254
                || !EMAIL_PATTERN.matcher(email.trim()).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ingresa un correo electrónico válido.");
        }
        JavaMailSender mailSender = mailSenders.getIfAvailable();
        if (mailSender == null || senderAddress.isBlank() || smtpPassword.isBlank() || frontendUrl.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "La recuperación por correo no está configurada en el servidor.");
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        Optional<Cliente> customer = customers.findByEmail(normalizedEmail);
        if (customer.isEmpty()) {
            return;
        }

        Cliente account = customer.get();
        resetTokens.deleteByExpiresAtBefore(LocalDateTime.now());
        resetTokens.deleteByCustomer_Id(account.getId());

        String rawToken = createToken();
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(expirationMinutes);
        resetTokens.save(new PasswordResetToken(account, hashToken(rawToken), expiresAt));

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(senderAddress);
        message.setTo(account.getEmail());
        message.setSubject("Recupera tu contraseña de NailStudio");
        message.setText("""
                Hola %s,

                Recibimos una solicitud para restablecer la contraseña de tu cuenta.
                Usa este enlace dentro de los próximos %d minutos:

                %s/account/reset-password?token=%s

                Si no solicitaste este cambio, puedes ignorar este correo.
                """.formatted(
                account.getNombreCompleto(),
                expirationMinutes,
                frontendUrl,
                rawToken));
        try {
            mailSender.send(message);
        } catch (MailException exception) {
            LOGGER.error("No se pudo enviar el correo de recuperación para la cuenta {}.", account.getId(), exception);
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No pudimos enviar el correo de recuperación. Inténtalo nuevamente.");
        }
    }

    @Transactional
    public void resetPassword(String token, String password) {
        if (token == null || token.isBlank() || token.length() > 128) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El enlace de recuperación es inválido o venció. Solicita uno nuevo.");
        }
        if (password == null || password.length() < PASSWORD_MIN_LENGTH || password.length() > PASSWORD_MAX_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La contraseña debe tener entre 4 y 10 caracteres.");
        }

        PasswordResetToken resetToken = resetTokens
                .findValidTokenForUpdate(hashToken(token), LocalDateTime.now())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "El enlace de recuperación es inválido o venció. Solicita uno nuevo."));
        Cliente customer = resetToken.getCustomer();
        customer.setContrasena(passwordEncoder.encode(password));
        customers.save(customer);
        resetTokens.delete(resetToken);
    }

    private String createToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 no está disponible en este servidor.", exception);
        }
    }
}
