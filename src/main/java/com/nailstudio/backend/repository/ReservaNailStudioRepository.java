package com.nailstudio.backend.repository;

import com.nailstudio.backend.model.ReservaNailStudio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ReservaNailStudioRepository extends JpaRepository<ReservaNailStudio, String> {
    List<ReservaNailStudio> findByEmailIgnoreCase(String email);

    List<ReservaNailStudio> findByFechaAndEstadoPagoIgnoreCaseAndEstadoNotIgnoreCase(
            LocalDate fecha,
            String estadoPago,
            String estadoExcluido);
}
