package com.nailstudio.backend.dto;

import java.util.List;

/** Datos editables de un servicio; el precio y la duración se validan en el servidor. */
public record ServicioRequest(
        String name,
        String description,
        String fullDescription,
        Integer durationMinutes,
        Integer price,
        String image,
        String categoryId,
        List<String> features,
        String status) {
}
