package com.nailstudio.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Data;
import lombok.NoArgsConstructor;

@Embeddable
@Data
@NoArgsConstructor
public class ReservaServicioNailStudio {

    @Column(name = "servicio_id", length = 100)
    private String id;

    @Column(name = "nombre_servicio", length = 150)
    private String nombre;

    @Column(name = "precio_servicio")
    private Integer precio;

    @Column(name = "duracion_minutos")
    private Integer duracionMinutos;

    public ReservaServicioNailStudio(String id, String nombre, Integer precio, Integer duracionMinutos) {
        this.id = id;
        this.nombre = nombre;
        this.precio = precio;
        this.duracionMinutos = duracionMinutos;
    }
}
