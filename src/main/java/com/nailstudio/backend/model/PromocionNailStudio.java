package com.nailstudio.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.FetchType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

@Entity
@Table(name = "nailstudio_promocion")
@Data
@NoArgsConstructor
public class PromocionNailStudio {

    @Id
    @Column(length = 100)
    private String id;

    @Column(nullable = false, length = 150)
    private String nombre;

    @Column(nullable = false, length = 600)
    private String descripcion;

    @Column(nullable = false, length = 1000)
    private String imagen;

    @Column(nullable = false)
    private Integer precioOriginal;

    @Column(nullable = false)
    private Integer precioPromocional;

    @Column(nullable = false)
    private Integer porcentajeDescuento;

    @Column(nullable = false)
    private LocalDate fechaInicio;

    @Column(nullable = false)
    private LocalDate fechaFin;

    @Column(nullable = false, length = 30)
    private String estado = "Activa";

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "nailstudio_promocion_descuento",
            joinColumns = @JoinColumn(name = "promocion_id"))
    @MapKeyColumn(name = "servicio_id", length = 100)
    @Column(name = "porcentaje_descuento", nullable = false)
    private Map<String, Integer> descuentosPorServicio = new LinkedHashMap<>();
}
