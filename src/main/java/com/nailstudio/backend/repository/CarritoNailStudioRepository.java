package com.nailstudio.backend.repository;

import com.nailstudio.backend.model.CarritoNailStudio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CarritoNailStudioRepository extends JpaRepository<CarritoNailStudio, Long> {
    Optional<CarritoNailStudio> findByCliente_Id(Long clienteId);
}
