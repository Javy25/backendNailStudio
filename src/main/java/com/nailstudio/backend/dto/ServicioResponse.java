package com.nailstudio.backend.dto;

import com.nailstudio.backend.model.ServicioNailStudio;

import java.util.List;

/** Contrato público del catálogo de servicios NailStudio. */
public record ServicioResponse(
        String id,
        String name,
        String description,
        String fullDescription,
        Integer durationMinutes,
        Integer price,
        String image,
        String categoryId,
        String categoryName,
        List<String> features,
        String status) {

    public static ServicioResponse desde(ServicioNailStudio servicio, String categoryName) {
        return new ServicioResponse(
                servicio.getId(),
                servicio.getNombre(),
                servicio.getDescripcion(),
                servicio.getDescripcionCompleta(),
                servicio.getDuracionMinutos(),
                servicio.getPrecio(),
                servicio.getImagen(),
                servicio.getCategoriaId(),
                categoryName,
                servicio.getCaracteristicas() == null ? List.of() : List.copyOf(servicio.getCaracteristicas()),
                servicio.getEstado());
    }
}
