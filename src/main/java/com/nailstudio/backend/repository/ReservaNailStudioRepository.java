package com.nailstudio.backend.repository;

import com.nailstudio.backend.model.ReservaNailStudio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReservaNailStudioRepository extends JpaRepository<ReservaNailStudio, String> {
    Optional<ReservaNailStudio> findByFlowToken(String flowToken);

    List<ReservaNailStudio> findByEmailIgnoreCase(String email);

    List<ReservaNailStudio> findByFechaAndEstadoPagoIgnoreCaseAndEstadoNotIgnoreCase(
            LocalDate fecha,
            String estadoPago,
            String estadoExcluido);
}
