package com.nailstudio.backend.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "nailstudio_carrito")
@Getter
@Setter
@NoArgsConstructor
public class CarritoNailStudio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false, unique = true)
    private Cliente cliente;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "nailstudio_carrito_servicio", joinColumns = @JoinColumn(name = "carrito_id"))
    private List<ServicioCarrito> items = new ArrayList<>();

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    public static class ServicioCarrito {

        @Column(name = "servicio_id", nullable = false, length = 100)
        private String servicioId;

        public ServicioCarrito(String servicioId) {
            this.servicioId = servicioId;
        }
    }
}
