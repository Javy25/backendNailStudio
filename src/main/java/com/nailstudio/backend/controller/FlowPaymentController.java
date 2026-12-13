package com.nailstudio.backend.controller;

import com.nailstudio.backend.model.ReservaNailStudio;
import com.nailstudio.backend.repository.ReservaNailStudioRepository;
import com.nailstudio.backend.service.FlowPaymentService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.view.RedirectView;

@RestController
@RequestMapping("/api/v1/payments/flow")
public class FlowPaymentController {

    private final ReservaNailStudioRepository reservations;
    private final FlowPaymentService flow;
    private final String frontendUrl;

    public FlowPaymentController(
            ReservaNailStudioRepository reservations,
            FlowPaymentService flow,
            @Value("${nailstudio.frontend-url:https://valentina0411005.github.io/NailStudio}") String frontendUrl) {
        this.reservations = reservations;
        this.flow = flow;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    @PostMapping("/confirmation")
    public ResponseEntity<Void> confirmacion(@RequestParam String token) {
        actualizarPago(token);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/return")
    public RedirectView retorno(@RequestParam String reservationId, @RequestParam String token) {
        ReservaNailStudio reservation = reservations.findById(reservationId).orElse(null);
        if (reservation == null || !token.equals(reservation.getFlowToken())) {
            return new RedirectView(frontendUrl + "/checkout/failure");
        }
        actualizarPago(token);
        ReservaNailStudio updated = reservations.findById(reservationId).orElseThrow();
        String path = "Pagado".equals(updated.getEstadoPago())
                ? "/checkout/success/" + reservationId
                : "/checkout/failure";
        return new RedirectView(frontendUrl + path);
    }

    private void actualizarPago(String token) {
        ReservaNailStudio reservation = reservations.findByFlowToken(token)
                .orElseThrow(() -> new IllegalArgumentException("No existe una reserva asociada al pago."));
        int status = flow.getStatus(token);
        if (status == 2) {
            reservation.setEstadoPago("Pagado");
        } else if (status == 3 || status == 4) {
            reservation.setEstadoPago("Rechazado");
        }
        reservations.save(reservation);
    }
}
