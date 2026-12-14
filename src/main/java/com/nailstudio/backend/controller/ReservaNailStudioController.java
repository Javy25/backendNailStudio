package com.nailstudio.backend.controller;

import com.nailstudio.backend.model.ReservaNailStudio;
import com.nailstudio.backend.model.ReservaServicioNailStudio;
import com.nailstudio.backend.model.ServicioNailStudio;
import com.nailstudio.backend.model.PromocionNailStudio;
import com.nailstudio.backend.repository.ClienteRepository;
import com.nailstudio.backend.repository.PromocionNailStudioRepository;
import com.nailstudio.backend.repository.ReservaNailStudioRepository;
import com.nailstudio.backend.repository.ServicioNailStudioRepository;
import com.nailstudio.backend.service.MercadoPagoPaymentService;
import com.nailstudio.backend.service.MercadoPagoPaymentService.MercadoPagoApiException;
import com.nailstudio.backend.service.MercadoPagoPaymentService.MercadoPagoNotConfiguredException;
import com.nailstudio.backend.service.MercadoPagoPaymentService.PaymentLink;
import com.nailstudio.backend.service.PaymentInstructionEmailService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.client.RestClientException;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reservations")
public class ReservaNailStudioController {

    private static final Set<LocalTime> APPOINTMENT_TIMES = Set.of(
            LocalTime.of(10, 0), LocalTime.of(11, 30), LocalTime.of(13, 0),
            LocalTime.of(15, 0), LocalTime.of(16, 30));

    private final ReservaNailStudioRepository reservas;
    private final ServicioNailStudioRepository servicios;
    private final PromocionNailStudioRepository promociones;
    private final ClienteRepository clientes;
    private final MercadoPagoPaymentService mercadoPago;
    private final PaymentInstructionEmailService paymentInstructions;
    private final int paymentHoldMinutes;

    public ReservaNailStudioController(
            ReservaNailStudioRepository reservas,
            ServicioNailStudioRepository servicios,
            PromocionNailStudioRepository promociones,
            ClienteRepository clientes,
            MercadoPagoPaymentService mercadoPago,
            PaymentInstructionEmailService paymentInstructions,
            @Value("${nailstudio.payments.reservation-hold-minutes:15}") int paymentHoldMinutes) {
        this.reservas = reservas;
        this.servicios = servicios;
        this.promociones = promociones;
        this.clientes = clientes;
        this.mercadoPago = mercadoPago;
        this.paymentInstructions = paymentInstructions;
        this.paymentHoldMinutes = Math.max(1, paymentHoldMinutes);
    }

    @PostMapping
    @Transactional
    public ResponseEntity<?> crear(@RequestBody ReservationRequest request) {
        try {
            validar(request);
            List<ReservationLine> lines = request.items().stream()
                    .map(this::prepareLine)
                    .toList();
            List<ReservaServicioNailStudio> items = lines.stream()
                    .map(ReservationLine::service)
                    .toList();
            LocalDate appointmentDate = LocalDate.parse(request.appointment().date());
            LocalTime appointmentTime = LocalTime.parse(request.appointment().time());
            int durationMinutes = items.stream().mapToInt(ReservaServicioNailStudio::getDuracionMinutos).sum();
            ensureAvailable(appointmentDate, appointmentTime, durationMinutes);
            int subtotal = items.stream().mapToInt(ReservaServicioNailStudio::getPrecio).sum();
            int discount = lines.stream().mapToInt(ReservationLine::discount).sum();

            ReservaNailStudio reservation = new ReservaNailStudio();
            reservation.setId(UUID.randomUUID().toString());
            reservation.setNombre(request.customer().firstName().trim());
            reservation.setApellido(request.customer().lastName().trim());
            reservation.setEmail(request.customer().email().trim().toLowerCase());
            reservation.setTelefono(request.customer().phone().trim());
            reservation.setFecha(appointmentDate);
            reservation.setHora(appointmentTime);
            reservation.setItems(items);
            reservation.setSubtotal(subtotal);
            reservation.setDescuento(discount);
            reservation.setTotal(subtotal - discount);
            reservation.setEstado("Pendiente de confirmación");
            reservation.setEstadoPago("Pendiente");
            reservation.setFechaCreacion(LocalDateTime.now());
            reservas.save(reservation);

            PaymentLink link = mercadoPago.createPayment(reservation);
            reservation.setMercadoPagoPreferenceId(link.preferenceId());
            reservas.save(reservation);
            paymentInstructions.sendPaymentInstructions(reservation);
            return ResponseEntity.ok(
                    new CheckoutResponse(reservation.getId(), link.url()));
        } catch (MercadoPagoNotConfiguredException exception) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("message", exception.getMessage()));
        } catch (MercadoPagoApiException exception) {
            return ResponseEntity.status(exception.getStatusCode())
                    .body(Map.of("message", exception.getMessage()));
        } catch (RestClientException exception) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("message", "No fue posible iniciar el checkout. Intenta nuevamente."));
        } catch (SlotUnavailableException exception) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", exception.getMessage()));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(Map.of("message", exception.getMessage()));
        }
    }

    @GetMapping("/availability")
    @Transactional(readOnly = true)
    public ResponseEntity<?> disponibilidad(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam String serviceIds) {
        List<String> ids = List.of(serviceIds.split(",")).stream()
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Selecciona al menos un servicio."));
        }

        List<ServicioNailStudio> selectedServices = ids.stream()
                .map(id -> servicios.findById(id)
                        .filter(service -> !"Inactivo".equalsIgnoreCase(service.getEstado()))
                        .orElseThrow(() -> new IllegalArgumentException("Un servicio ya no está disponible.")))
                .toList();
        int durationMinutes = selectedServices.stream()
                .mapToInt(ServicioNailStudio::getDuracionMinutos)
                .sum();
        List<AvailabilitySlot> slots = APPOINTMENT_TIMES.stream().sorted()
                .map(time -> new AvailabilitySlot(
                        time.toString(),
                        !isInPast(date, time) && !isOccupied(date, time, durationMinutes)))
                .toList();
        return ResponseEntity.ok(slots);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReservationReceipt> obtener(@PathVariable String id) {
        return reservas.findById(id).map(reservation -> ResponseEntity.ok(receipt(reservation)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/mine")
    @Transactional(readOnly = true)
    public List<ReservationResponse> listarDelCliente(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Inicia sesión para ver tus reservas.");
        }
        long customerId;
        try {
            customerId = Long.parseLong(authentication.getName());
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "La sesión de cliente no es válida.");
        }
        String customerEmail = clientes.findById(customerId)
                .filter(customer -> "CLIENTE".equalsIgnoreCase(customer.getRol()))
                .map(customer -> customer.getEmail())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "La sesión de cliente no es válida."));
        return reservas.findByEmailIgnoreCase(customerEmail).stream().map(this::response).toList();
    }

    @SecurityRequirement(name = "BearerAuth")
    @GetMapping
    public List<ReservationResponse> listar(@RequestParam(required = false) String email) {
        return reservas.findAll().stream()
                .filter(reservation -> email == null || reservation.getEmail().equalsIgnoreCase(email.trim()))
                .map(this::response).toList();
    }

    @SecurityRequirement(name = "BearerAuth")
    @PutMapping("/{id}/status")
    public ResponseEntity<ReservationResponse> cambiarEstado(
            @PathVariable String id,
            @RequestBody StatusRequest request) {
        return reservas.findById(id).map(reservation -> {
            String status = "Pendiente".equals(request.status())
                    ? "Pendiente de confirmación"
                    : request.status();
            if (!List.of("Pendiente de confirmación", "Confirmada", "Cancelada", "Finalizada")
                    .contains(status)) {
                throw new IllegalArgumentException("El estado de reserva no es válido.");
            }
            reservation.setEstado(status);
            return ResponseEntity.ok(response(reservas.save(reservation)));
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> errorSolicitud(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(Map.of("message", exception.getMessage()));
    }

    private void validar(ReservationRequest request) {
        if (request == null || request.customer() == null || request.appointment() == null
                || request.items() == null || request.items().isEmpty()
                || request.items().stream().anyMatch(item -> item == null || blank(item.id()))) {
            throw new IllegalArgumentException("Completa los datos de contacto, horario y servicios.");
        }
        String paymentMethod = blank(request.paymentMethod()) ? "mercadopago" : request.paymentMethod();
        if (!"mercadopago".equalsIgnoreCase(paymentMethod.trim())
                || !mercadoPago.isMethodEnabled(paymentMethod)) {
            throw new IllegalArgumentException("El método de pago seleccionado no está habilitado.");
        }
        if (request.items().stream().map(ItemRequest::id).distinct().count() != request.items().size()) {
            throw new IllegalArgumentException("No repitas un servicio en la misma reserva.");
        }
        if (request.items().stream().filter(item -> !blank(item.promotionId())).count() > 1) {
            throw new IllegalArgumentException("Selecciona una sola oferta por reserva.");
        }

        var customer = request.customer();
        if (blank(customer.firstName()) || blank(customer.lastName()) || blank(customer.email())
                || blank(customer.phone())) {
            throw new IllegalArgumentException("Completa los datos de contacto.");
        }
        if (request.appointment().date() == null || request.appointment().time() == null) {
            throw new IllegalArgumentException("Indica la fecha y hora de tu cita.");
        }
        try {
            LocalDate date = LocalDate.parse(request.appointment().date());
            LocalTime time = LocalTime.parse(request.appointment().time());
            if (date.isBefore(LocalDate.now())) {
                throw new IllegalArgumentException("La fecha de la cita no puede estar en el pasado.");
            }
            if (!APPOINTMENT_TIMES.contains(time)) {
                throw new IllegalArgumentException("Selecciona uno de los horarios disponibles.");
            }
            if (date.equals(LocalDate.now()) && !time.isAfter(LocalTime.now())) {
                throw new IllegalArgumentException("La hora de la cita debe ser futura.");
            }
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("La fecha u hora de la cita no es válida.");
        }
    }

    private void ensureAvailable(LocalDate date, LocalTime time, int durationMinutes) {
        if (isOccupied(date, time, durationMinutes)) {
            throw new SlotUnavailableException("Ese horario ya está ocupado. Selecciona otro horario disponible.");
        }
    }

    private boolean isOccupied(LocalDate date, LocalTime time, int durationMinutes) {
        LocalTime requestedEnd = time.plusMinutes(durationMinutes);
        LocalDateTime now = LocalDateTime.now();
        return reservas.findByFecha(date).stream()
                .filter(reservation -> !"Cancelada".equalsIgnoreCase(reservation.getEstado()))
                .filter(reservation -> "Pagado".equalsIgnoreCase(reservation.getEstadoPago())
                        || ("Pendiente".equalsIgnoreCase(reservation.getEstadoPago())
                                && reservation.getFechaCreacion().plusMinutes(paymentHoldMinutes).isAfter(now)))
                .anyMatch(reservation -> {
                    LocalTime bookedEnd = reservation.getHora().plusMinutes(
                            reservation.getItems().stream()
                                    .mapToInt(ReservaServicioNailStudio::getDuracionMinutos)
                                    .sum());
                    return time.isBefore(bookedEnd) && reservation.getHora().isBefore(requestedEnd);
                });
    }

    private boolean isInPast(LocalDate date, LocalTime time) {
        return date.isBefore(LocalDate.now())
                || (date.equals(LocalDate.now()) && !time.isAfter(LocalTime.now()));
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private ReservaServicioNailStudio snapshot(ServicioNailStudio service) {
        return new ReservaServicioNailStudio(
                service.getId(), service.getNombre(), service.getPrecio(), service.getDuracionMinutos());
    }

    private ReservationLine prepareLine(ItemRequest item) {
        ServicioNailStudio service = servicios.findById(item.id())
                .filter(candidate -> !"Inactivo".equalsIgnoreCase(candidate.getEstado()))
                .orElseThrow(() -> new IllegalArgumentException("Un servicio ya no está disponible."));
        int discount = 0;
        if (!blank(item.promotionId())) {
            PromocionNailStudio promotion = promociones.findById(item.promotionId())
                    .filter(candidate -> "Activa".equalsIgnoreCase(candidate.getEstado()))
                    .filter(candidate -> !LocalDate.now().isBefore(candidate.getFechaInicio())
                            && !LocalDate.now().isAfter(candidate.getFechaFin()))
                    .orElseThrow(() -> new IllegalArgumentException("La oferta ya no está disponible."));
            Integer discountPercent = promotion.getDescuentosPorServicio().get(service.getId());
            if (discountPercent == null) {
                throw new IllegalArgumentException("El servicio seleccionado no pertenece a esta oferta.");
            }
            discount = (int) Math.round(service.getPrecio() * discountPercent / 100.0);
        }
        return new ReservationLine(snapshot(service), discount);
    }

    private ReservationResponse response(ReservaNailStudio reservation) {
        return new ReservationResponse(
                reservation.getId(),
                reservation.getEstado(),
                reservation.getEstadoPago(),
                reservation.getFechaCreacion().toString(),
                new Customer(reservation.getNombre(), reservation.getApellido(), reservation.getEmail(), reservation.getTelefono()),
                new Appointment(reservation.getFecha().toString(), reservation.getHora().toString()),
                reservation.getItems().stream()
                        .map(item -> new ServiceItem(item.getId(), item.getNombre(), item.getPrecio(), item.getDuracionMinutos()))
                        .toList(),
                reservation.getSubtotal(),
                reservation.getDescuento(),
                reservation.getTotal(),
                "mercadopago");
    }

    private ReservationReceipt receipt(ReservaNailStudio reservation) {
        return new ReservationReceipt(
                reservation.getId(),
                reservation.getEstado(),
                reservation.getEstadoPago(),
                reservation.getFecha().toString(),
                reservation.getHora().toString(),
                reservation.getItems().stream()
                        .map(item -> new ServiceItem(item.getId(), item.getNombre(), item.getPrecio(), item.getDuracionMinutos()))
                        .toList(),
                reservation.getSubtotal(),
                reservation.getDescuento(),
                reservation.getTotal());
    }

    public record CustomerRequest(String firstName, String lastName, String email, String phone) {
    }

    public record AppointmentRequest(String date, String time) {
    }

    public record ItemRequest(String id, String promotionId) {
    }

    public record ReservationRequest(
            CustomerRequest customer, AppointmentRequest appointment, List<ItemRequest> items, String paymentMethod) {
    }

    public record CheckoutResponse(String id, String checkoutUrl) {
    }

    public record AvailabilitySlot(String time, boolean available) {
    }

    public record StatusRequest(String status) {
    }

    public record Customer(String firstName, String lastName, String email, String phone) {
    }

    public record Appointment(String date, String time) {
    }

    public record ServiceItem(String id, String name, Integer price, Integer durationMinutes) {
    }

    public record ReservationResponse(
            String id, String status, String paymentStatus, String createdAt,
            Customer customer, Appointment appointment, List<ServiceItem> items,
            Integer subtotal, Integer discount, Integer total, String paymentMethod) {
    }

    public record ReservationReceipt(
            String id, String status, String paymentStatus, String date, String time,
            List<ServiceItem> items, Integer subtotal, Integer discount, Integer total) {
    }

    private static class SlotUnavailableException extends RuntimeException {
        private SlotUnavailableException(String message) {
            super(message);
        }
    }

    private record ReservationLine(ReservaServicioNailStudio service, int discount) {
    }
}
