package com.nailstudio.backend.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Entidad JPA con los datos de perfil y acceso del cliente; la contraseña se acepta
 * al escribir el JSON, pero nunca se incluye en las respuestas serializadas.
 */
@Entity
@Table(name = "cliente")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nombreCompleto", length = 150, nullable = false)
    @JsonProperty("nombreCompleto")
    private String nombreCompleto;

    @Column(name = "email", length = 254, unique = true)
    private String email;

    // BCrypt necesita más espacio que una contraseña en texto plano; Hibernate amplía la columna.
    @Column(name = "contrasena", length = 100)
    // WRITE_ONLY permite recibirla en solicitudes sin exponerla en respuestas del API.
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String contrasena;

    @Column(name = "numero", length = 32)
    private String numero;

    @Column(name = "run", length = 10)
    private String run;

    @Column(name = "fecha_nacimiento")
    private java.time.LocalDate fechaNacimiento;

    @Column(name = "direccion", length = 255)
    private String direccion;

    @Column(name = "region", length = 100)
    private String region;

    @Column(name = "comuna", length = 100)
    private String comuna;

    @Column(name = "rol", length = 20)
    private String rol = "CLIENTE";

    @Column(name = "estado", length = 20)
    private String estado = "Activo";

    @Column(name = "fecha_creacion")
    private LocalDateTime fechaCreacion = LocalDateTime.now();
}
