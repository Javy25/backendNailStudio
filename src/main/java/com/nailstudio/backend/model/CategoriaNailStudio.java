package com.nailstudio.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "nailstudio_categoria")
@Data
@NoArgsConstructor
public class CategoriaNailStudio {

    @Id
    @Column(length = 100)
    private String id;

    @Column(nullable = false, unique = true, length = 150)
    private String nombre;

    @Column(length = 600)
    private String descripcion;

    public CategoriaNailStudio(String id, String nombre, String descripcion) {
        this.id = id;
        this.nombre = nombre;
        this.descripcion = descripcion;
    }
}
