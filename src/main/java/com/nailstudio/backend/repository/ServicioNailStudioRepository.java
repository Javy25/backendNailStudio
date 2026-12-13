package com.nailstudio.backend.repository;

import com.nailstudio.backend.model.ServicioNailStudio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ServicioNailStudioRepository extends JpaRepository<ServicioNailStudio, String> {
    List<ServicioNailStudio> findByEstadoNotIgnoreCase(String estado);
    List<ServicioNailStudio> findByCategoriaIdAndEstadoNotIgnoreCase(String categoriaId, String estado);
}
