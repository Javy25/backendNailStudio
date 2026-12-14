package com.nailstudio.backend;

import com.nailstudio.backend.model.Cliente;
import com.nailstudio.backend.model.ReservaNailStudio;
import com.nailstudio.backend.model.ReservaServicioNailStudio;
import com.nailstudio.backend.repository.ClienteRepository;
import com.nailstudio.backend.repository.ReservaNailStudioRepository;
import com.nailstudio.backend.repository.CarritoNailStudioRepository;
import com.nailstudio.backend.repository.ServicioNailStudioRepository;
import com.nailstudio.backend.repository.MensajeContactoNailStudioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.Cookie;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.verify;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NailStudioApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ReservaNailStudioRepository reservations;

    @Autowired
    private ClienteRepository customers;

    @Autowired
    private CarritoNailStudioRepository carts;

    @Autowired
    private ServicioNailStudioRepository services;

    @Autowired
    private MensajeContactoNailStudioRepository contactMessages;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private JavaMailSender mailSender;

    @Test
    void expiredSessionCookieDoesNotBlockPublicPromotions() throws Exception {
        mockMvc.perform(get("/api/v1/promotions")
                        .cookie(new Cookie("NAILSTUDIO_AUTH", "expired-token")))
                .andExpect(status().isOk());
    }

    @Test
    void registrationHashesPasswordAndLoginReturnsStoreJwt() throws Exception {
        String email = "customer-" + System.nanoTime() + "@gmail.com";
        mockMvc.perform(post("/api/clientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(email, "nail123", "12345678-5",
                                LocalDate.of(2000, 1, 1), "La Florida")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contrasena").doesNotExist());

        Cliente customer = customers.findByEmail(email).orElseThrow();
        org.junit.jupiter.api.Assertions.assertTrue(customer.getContrasena().startsWith("$2"));
        org.junit.jupiter.api.Assertions.assertEquals("La Florida", customer.getComuna());
        org.junit.jupiter.api.Assertions.assertEquals("Región Metropolitana de Santiago", customer.getRegion());
        org.junit.jupiter.api.Assertions.assertEquals("12345678-5", customer.getRun());

        mockMvc.perform(post("/api/v1/clientes/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","contrasena":"nail123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andExpect(header().exists(HttpHeaders.AUTHORIZATION))
                .andExpect(header().string("X-Auth-Role", "CLIENTE"))
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void allowlistedAdministratorCanRegisterAndSignInWithPassword() throws Exception {
        String email = "admin@gmail.com";
        mockMvc.perform(post("/api/v1/clientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(email, "nail123")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/clientes/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","contrasena":"nail123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Auth-Role", "ADMIN"));

        org.junit.jupiter.api.Assertions.assertEquals(
                "ADMIN",
                customers.findByEmail(email).orElseThrow().getRol());
    }

    @Test
    void registrationValidatesFieldsRunCoverageAndDuplicateEmailWithBadRequest() throws Exception {
        String baseEmail = "validate-" + System.nanoTime() + "@gmail.com";
        mockMvc.perform(post("/api/v1/clientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(baseEmail, "pass1234")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/clientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(baseEmail.toUpperCase(), "pass1234")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Ya existe")));

        mockMvc.perform(post("/api/v1/clientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson("not-allowed@example.com", "pass1234")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/clientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson("bad-run-" + System.nanoTime() + "@gmail.com",
                                "pass1234", "12345678-0", null, "Macul")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("RUN")));

        mockMvc.perform(post("/api/v1/clientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson("bad-commune-" + System.nanoTime() + "@gmail.com",
                                "pass1234", null, null, "Providencia")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("comuna")));

        mockMvc.perform(post("/api/v1/clientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson("bad-password-" + System.nanoTime() + "@gmail.com", "abc")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/clientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson("bad-phone-" + System.nanoTime() + "@gmail.com", "pass1234")
                                .replace("+56 9 1234 5678", "abcde")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/clientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson("future-birth-" + System.nanoTime() + "@gmail.com",
                                "pass1234").replace("\"fechaNacimiento\":null", "\"fechaNacimiento\":\"2099-01-01\"")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void passwordRecoveryEndpointsArePublicAndReturnGenericRequestsForUnknownEmails() throws Exception {
        mockMvc.perform(post("/api/v1/clientes/password-recovery")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"cliente@gmail.com"}
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Si existe")));

        mockMvc.perform(post("/api/v1/clientes/password-reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"invalid-token","password":"newpass"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("inválido")));
    }

    @Test
    void passwordRecoverySendsOneUseTokenAndUpdatesTheAccountPassword() throws Exception {
        String email = "recovery-" + System.nanoTime() + "@gmail.com";
        mockMvc.perform(post("/api/v1/clientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(email, "oldpass")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/clientes/password-recovery")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s"}
                                """.formatted(email)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Si existe")));

        ArgumentCaptor<SimpleMailMessage> messageCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(messageCaptor.capture());
        Matcher tokenMatcher = Pattern.compile("token=([A-Za-z0-9_-]+)")
                .matcher(messageCaptor.getValue().getText());
        org.junit.jupiter.api.Assertions.assertTrue(tokenMatcher.find());
        String token = tokenMatcher.group(1);

        mockMvc.perform(post("/api/v1/clientes/password-reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","password":"newpass"}
                                """.formatted(token)))
                .andExpect(status().isNoContent());

        Cliente updated = customers.findByEmail(email).orElseThrow();
        org.junit.jupiter.api.Assertions.assertTrue(passwordEncoder.matches("newpass", updated.getContrasena()));
        mockMvc.perform(post("/api/v1/clientes/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","contrasena":"oldpass"}
                                """.formatted(email)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/clientes/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","contrasena":"newpass"}
                                """.formatted(email)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/clientes/password-reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","password":"thirdpass"}
                                """.formatted(token)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void customerCanReadOnlyTheirOwnReservations() throws Exception {
        String customerEmail = "profile-" + System.nanoTime() + "@gmail.com";
        String otherEmail = "other-profile-" + System.nanoTime() + "@gmail.com";
        createAccount(customerEmail, "CLIENTE");
        createAccount(otherEmail, "CLIENTE");
        Cookie customerCookie = loginCookie(customerEmail, "securepass123", "CLIENTE");

        ReservaNailStudio customerReservation = createReservationForRoleTest();
        customerReservation.setEmail(customerEmail);
        reservations.saveAndFlush(customerReservation);
        ReservaNailStudio otherReservation = createReservationForRoleTest();
        otherReservation.setEmail(otherEmail);
        reservations.saveAndFlush(otherReservation);

        mockMvc.perform(get("/api/v1/reservations/mine"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/reservations/mine").cookie(customerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].customer.email").value(customerEmail));
        mockMvc.perform(get("/api/v1/reservations?email=" + customerEmail).cookie(customerCookie))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCartIsStoredInH2AndRestoredUsingTheHttpOnlySessionCookie() throws Exception {
        String email = "cart-" + System.nanoTime() + "@gmail.com";
        mockMvc.perform(post("/api/v1/clientes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(email, "nail123")))
                .andExpect(status().isOk());

        MvcResult login = mockMvc.perform(post("/api/v1/clientes/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","contrasena":"nail123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpServletResponse loginResponse = login.getResponse();
        String token = loginResponse.getHeader(HttpHeaders.AUTHORIZATION).substring("Bearer ".length());
        org.junit.jupiter.api.Assertions.assertTrue(
                loginResponse.getHeader(HttpHeaders.SET_COOKIE).contains("HttpOnly"));
        Cliente customer = customers.findByEmail(email).orElseThrow();
        String serviceId = services.findAll().get(0).getId();
        Cookie authCookie = new Cookie("NAILSTUDIO_AUTH", token);

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/cart")
                        .cookie(authCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"id":"%s"},{"id":"%s"}]}
                                """.formatted(serviceId, serviceId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(serviceId));

        org.junit.jupiter.api.Assertions.assertTrue(carts.findByCliente_Id(customer.getId()).isPresent());
        mockMvc.perform(get("/api/v1/cart").cookie(authCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(serviceId));
        mockMvc.perform(get("/api/v1/clientes/session").cookie(authCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void contactEndpointValidatesAndPersistsMessagesInH2() throws Exception {
        mockMvc.perform(post("/api/contacto")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Ana Pérez","email":"ana@example.com","phone":"+56 9 1234 5678",
                                 "subject":"Consulta","message":"Quiero conocer más detalles."}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.status").value("Recibido"));

        org.junit.jupiter.api.Assertions.assertEquals(1, contactMessages.count());

        mockMvc.perform(post("/api/v1/contacto")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Ana","email":"ana@example.com","phone":"inválido",
                                 "subject":"Consulta","message":"Mensaje suficientemente largo."}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("teléfono")));
    }

    @Test
    void cartRequiresAnAuthenticatedCustomer() throws Exception {
        mockMvc.perform(get("/api/v1/cart"))
                .andExpect(status().isUnauthorized());
    }

    private String registrationJson(String email, String password) {
        return registrationJson(email, password, null, null, "La Florida");
    }

    private String registrationJson(
            String email,
            String password,
            String run,
            LocalDate birthDate,
            String commune) {
        String runJson = run == null ? "null" : "\"" + run + "\"";
        String birthDateJson = birthDate == null ? "null" : "\"" + birthDate + "\"";
        return """
                {"nombreCompleto":"Cliente NailStudio","email":"%s","numero":"+56 9 1234 5678",
                 "contrasena":"%s","run":%s,"fechaNacimiento":%s,"direccion":"Av. Vicuña 123",
                 "region":"Región Metropolitana de Santiago","comuna":"%s"}
                """.formatted(email, password, runJson, birthDateJson, commune);
    }

    @Test
    void publicCatalogUsesNailStudioServiceContract() throws Exception {
        mockMvc.perform(get("/api/v1/services"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").exists())
                .andExpect(jsonPath("$[0].durationMinutes").exists())
                .andExpect(jsonPath("$[0].categoryName").exists());
    }

    @Test
    void catalogImagesArePubliclyAccessible() throws Exception {
        mockMvc.perform(get("/images/manicure-detail.jpg"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentTypeCompatibleWith(MediaType.IMAGE_JPEG));
    }

    @Test
    void publicCategoriesAndPromotionsUseStoreContracts() throws Exception {
        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").exists());
        mockMvc.perform(get("/api/v1/promotions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].promotionalPrice").exists())
                .andExpect(jsonPath("$[0].serviceDiscounts['reparacion-unas']").value(5));
    }

    @Test
    void apiDocumentsOnlyTheNailStudioCatalog() throws Exception {
        mockMvc.perform(get("/v3/api-docs/v1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("NailStudio API"))
                .andExpect(jsonPath("$.paths['/api/v1/services']").exists());
    }

    @Test
    void checkoutDoesNotTrustClientPriceOrClaimSuccessWithoutMercadoPagoConfiguration() throws Exception {
        String date = LocalDate.now().plusDays(1).toString();
        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customer":{"firstName":"Ana","lastName":"Pérez","email":"ana@example.com","phone":"+56912345678"},
                                  "appointment":{"date":"%s","time":"11:30"},
                                  "items":[{"id":"manicure-tradicional","price":1,"durationMinutes":1}]
                                }
                                """.formatted(date)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("MERCADOPAGO_ACCESS_TOKEN")));

        var reservation = reservations.findAll().get(0);
        org.junit.jupiter.api.Assertions.assertEquals(18000, reservation.getTotal());
        org.junit.jupiter.api.Assertions.assertEquals("Pendiente", reservation.getEstadoPago());
    }

    @Test
    void postReservationWithoutBearerIsNotRejectedBySecurity() throws Exception {
        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value(org.hamcrest.Matchers.containsString("datos de contacto")));
    }

    @Test
    void paymentMethodsArePublicAndReceiptEndpointsExposeNoCustomerDetails() throws Exception {
        mockMvc.perform(get("/api/v1/payments/methods"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        ReservaNailStudio reservation = createReservationForRoleTest();
        mockMvc.perform(get("/api/v1/reservations/" + reservation.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reservation.getId()))
                .andExpect(jsonPath("$.paymentStatus").value("Pagado"))
                .andExpect(jsonPath("$.customer").doesNotExist())
                .andExpect(jsonPath("$.items[0].name").exists());
        mockMvc.perform(get("/api/v1/payments/mercadopago/status/" + reservation.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("Pagado"))
                .andExpect(jsonPath("$.customer").doesNotExist());
    }

    @Test
    void checkoutAppliesOnlyTheServerConfiguredDiscountForAnOfferedService() throws Exception {
        String date = LocalDate.now().plusDays(1).toString();
        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customer":{"firstName":"Ana","lastName":"Pérez","email":"ana@example.com","phone":"+56912345678"},
                                  "appointment":{"date":"%s","time":"11:30"},
                                  "items":[{"id":"manicure-rusa","price":1,"durationMinutes":1,"promotionId":"momento-manicure"}]
                                }
                                """.formatted(date)))
                .andExpect(status().isServiceUnavailable());

        var reservation = reservations.findAll().get(0);
        org.junit.jupiter.api.Assertions.assertEquals(30000, reservation.getSubtotal());
        org.junit.jupiter.api.Assertions.assertEquals(4500, reservation.getDescuento());
        org.junit.jupiter.api.Assertions.assertEquals(25500, reservation.getTotal());

        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customer":{"firstName":"Ana","lastName":"Pérez","email":"ana@example.com","phone":"+56912345678"},
                                  "appointment":{"date":"%s","time":"13:00"},
                                  "items":[{"id":"manicure-tradicional","promotionId":"momento-manicure"}]
                                }
                                """.formatted(date)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("no pertenece")));
    }

    @Test
    void checkoutRejectsTimesThatAreNotAppointmentSlots() throws Exception {
        String date = LocalDate.now().plusDays(1).toString();
        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customer":{"firstName":"Ana","lastName":"Pérez","email":"ana@example.com","phone":"+56912345678"},
                                  "appointment":{"date":"%s","time":"12:00"},
                                  "items":[{"id":"manicure-tradicional"}]
                                }
                                """.formatted(date)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("horarios disponibles")));
    }

    @Test
    void availabilityHoldsPendingBookingsTemporarilyAndBlocksPaidOverlappingSlots() throws Exception {
        LocalDate date = LocalDate.now().plusDays(2);
        var service = services.findById("manicure-tradicional").orElseThrow();
        ReservaNailStudio reservation = new ReservaNailStudio();
        reservation.setId("availability-test-" + System.nanoTime());
        reservation.setNombre("Ana");
        reservation.setApellido("Pérez");
        reservation.setEmail("ana@example.com");
        reservation.setTelefono("+56912345678");
        reservation.setFecha(date);
        reservation.setHora(LocalTime.of(10, 0));
        reservation.setItems(List.of(new ReservaServicioNailStudio(
                service.getId(), service.getNombre(), service.getPrecio(), 120)));
        reservation.setSubtotal(service.getPrecio());
        reservation.setDescuento(0);
        reservation.setTotal(service.getPrecio());
        reservation.setEstado("Pendiente de confirmación");
        reservation.setEstadoPago("Pendiente");
        reservation.setFechaCreacion(LocalDateTime.now());
        reservations.saveAndFlush(reservation);

        String availabilityUrl = "/api/v1/reservations/availability?date=%s&serviceIds=%s"
                .formatted(date, service.getId());
        mockMvc.perform(get(availabilityUrl))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].available").value(false))
                .andExpect(jsonPath("$[1].available").value(false));

        reservation.setFechaCreacion(LocalDateTime.now().minusMinutes(16));
        reservations.saveAndFlush(reservation);
        mockMvc.perform(get(availabilityUrl))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].available").value(true))
                .andExpect(jsonPath("$[1].available").value(true));

        reservation.setFechaCreacion(LocalDateTime.now());
        reservation.setEstadoPago("Pagado");
        reservations.saveAndFlush(reservation);
        mockMvc.perform(get(availabilityUrl))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].time").value("10:00"))
                .andExpect(jsonPath("$[0].available").value(false))
                .andExpect(jsonPath("$[1].time").value("11:30"))
                .andExpect(jsonPath("$[1].available").value(false))
                .andExpect(jsonPath("$[2].time").value("13:00"))
                .andExpect(jsonPath("$[2].available").value(true));

        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customer":{"firstName":"Ana","lastName":"Pérez","email":"ana@example.com","phone":"+56912345678"},
                                  "appointment":{"date":"%s","time":"11:30"},
                                  "items":[{"id":"%s"}]
                                }
                                """.formatted(date, service.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("ya está ocupado")));

        reservation.setEstado("Cancelada");
        reservations.saveAndFlush(reservation);
        mockMvc.perform(get(availabilityUrl))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].available").value(true))
                .andExpect(jsonPath("$[1].available").value(true));
    }

    @Test
    void adminUsersAndSellerReadOnlyAccessUsePersistedRolesAndReservations() throws Exception {
        Cliente admin = createAccount("admin-" + System.nanoTime() + "@gmail.com", "ADMIN");
        Cliente seller = createAccount("seller-" + System.nanoTime() + "@gmail.com", "VENDEDOR");
        Cookie adminCookie = loginCookie(admin.getEmail(), "securepass123", "ADMIN");
        Cookie sellerCookie = loginCookie(seller.getEmail(), "securepass123", "VENDEDOR");
        ReservaNailStudio reservation = createReservationForRoleTest();

        mockMvc.perform(get("/api/v1/admin/users").cookie(adminCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].role").exists());
        mockMvc.perform(get("/api/v1/admin/users").cookie(sellerCookie))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/services").cookie(sellerCookie))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/reservations").cookie(sellerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").exists());
        mockMvc.perform(get("/api/v1/reservations").cookie(loginCookieForCustomer()))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/reservations/" + reservation.getId() + "/status")
                        .cookie(sellerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"Confirmada\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/reservations/" + reservation.getId() + "/status")
                        .cookie(adminCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"Confirmada\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("Confirmada"));

        MvcResult createdUser = mockMvc.perform(post("/api/v1/admin/users")
                        .cookie(adminCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Vendedora nueva","email":"new-seller-%s@gmail.com",
                                 "phone":"+56 9 1234 5678","role":"VENDEDOR","status":"Activo",
                                 "password":"new-secure-pass"}
                                """.formatted(System.nanoTime())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("VENDEDOR"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn();
        var createdUserBody = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(createdUser.getResponse().getContentAsString());
        String createdEmail = createdUserBody.get("email").asText();
        String createdId = createdUserBody.get("id").asText();
        mockMvc.perform(post("/api/v1/clientes/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","contrasena":"new-secure-pass"}
                                """.formatted(createdEmail)))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Auth-Role", "VENDEDOR"));

        mockMvc.perform(put("/api/v1/admin/users/" + seller.getId())
                        .cookie(adminCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Vendedora editada","email":"%s","phone":"+56 9 1234 5678",
                                 "role":"VENDEDOR","status":"Activo"}
                                """.formatted(seller.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Vendedora editada"));
        mockMvc.perform(put("/api/v1/admin/users/" + seller.getId() + "/status")
                        .cookie(adminCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("Inactivo"));
        mockMvc.perform(get("/api/v1/reservations").cookie(sellerCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/admin/users/" + createdId).cookie(adminCookie))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/admin/users/" + admin.getId()).cookie(adminCookie))
                .andExpect(status().isConflict());
    }

    private Cliente createAccount(String email, String role) {
        Cliente customer = new Cliente();
        customer.setNombreCompleto(role + " NailStudio");
        customer.setEmail(email);
        customer.setNumero("+56 9 1234 5678");
        customer.setContrasena(passwordEncoder.encode("securepass123"));
        customer.setRol(role);
        customer.setEstado("Activo");
        customer.setFechaCreacion(LocalDateTime.now());
        return customers.saveAndFlush(customer);
    }

    private Cookie loginCookie(String email, String password, String role) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/v1/clientes/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","contrasena":"%s"}
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Auth-Role", role))
                .andReturn();
        String token = login.getResponse().getHeader(HttpHeaders.AUTHORIZATION).substring("Bearer ".length());
        return new Cookie("NAILSTUDIO_AUTH", token);
    }

    private Cookie loginCookieForCustomer() throws Exception {
        String email = "customer-role-" + System.nanoTime() + "@gmail.com";
        createAccount(email, "CLIENTE");
        return loginCookie(email, "securepass123", "CLIENTE");
    }

    private ReservaNailStudio createReservationForRoleTest() {
        ReservaNailStudio reservation = new ReservaNailStudio();
        reservation.setId("role-test-" + System.nanoTime());
        reservation.setNombre("Ana");
        reservation.setApellido("Pérez");
        reservation.setEmail("ana@example.com");
        reservation.setTelefono("+56912345678");
        reservation.setFecha(LocalDate.now().plusDays(1));
        reservation.setHora(LocalTime.of(10, 0));
        reservation.setItems(List.of(new ReservaServicioNailStudio(
                "manicure-tradicional", "Manicure tradicional", 18000, 45)));
        reservation.setSubtotal(18000);
        reservation.setDescuento(0);
        reservation.setTotal(18000);
        reservation.setEstado("Pendiente de confirmación");
        reservation.setEstadoPago("Pagado");
        reservation.setFechaCreacion(LocalDateTime.now());
        return reservations.saveAndFlush(reservation);
    }
}
