package com.nailstudio.backend.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "nailstudio_servicio")
@Data
@NoArgsConstructor
public class ServicioNailStudio {

    @Id
    @Column(length = 100)
    private String id;

    @Column(nullable = false, unique = true, length = 150)
    private String nombre;

    @Column(nullable = false, length = 600)
    private String descripcion;

    @Column(nullable = false, length = 2000)
    private String descripcionCompleta;

    @Column(nullable = false)
    private Integer duracionMinutos;

    @Column(nullable = false)
    private Integer precio;

    @Column(nullable = false, length = 1000)
    private String imagen;

    @Column(nullable = false, length = 100)
    private String categoriaId;

    @ElementCollection
    @CollectionTable(name = "nailstudio_servicio_caracteristica", joinColumns = @JoinColumn(name = "servicio_id"))
    @Column(name = "caracteristica", nullable = false, length = 150)
    private List<String> caracteristicas = new ArrayList<>();

    @Column(nullable = false, length = 30)
    private String estado = "Disponible";
}
