package com.nailstudio.backend.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "nailstudio_reserva")
@Data
@NoArgsConstructor
public class ReservaNailStudio {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(nullable = false, length = 100)
    private String apellido;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(nullable = false, length = 40)
    private String telefono;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(nullable = false)
    private LocalTime hora;

    @ElementCollection
    @CollectionTable(name = "nailstudio_reserva_servicio", joinColumns = @JoinColumn(name = "reserva_id"))
    private List<ReservaServicioNailStudio> items = new ArrayList<>();

    @Column(nullable = false)
    private Integer subtotal;

    @Column(nullable = false)
    private Integer descuento;

    @Column(nullable = false)
    private Integer total;

    @Column(nullable = false, length = 50)
    private String estado = "Pendiente de confirmación";

    @Column(nullable = false, length = 30)
    private String estadoPago = "Pendiente";

    @Column(nullable = false)
    private LocalDateTime fechaCreacion = LocalDateTime.now();

    @Column(length = 200)
    private String flowToken;

    @Column(length = 50)
    private String flowOrder;
}
