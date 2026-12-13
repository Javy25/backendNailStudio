package com.nailstudio.backend.controller;

import com.nailstudio.backend.dto.ServicioRequest;
import com.nailstudio.backend.dto.ServicioResponse;
import com.nailstudio.backend.model.ServicioNailStudio;
import com.nailstudio.backend.repository.CategoriaNailStudioRepository;
import com.nailstudio.backend.repository.ServicioNailStudioRepository;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/** Publica el catálogo de servicios que consume la tienda NailStudio. */
@RestController
@RequestMapping("/api/v1/services")
public class ServicioController {

    private final ServicioNailStudioRepository servicios;
    private final CategoriaNailStudioRepository categorias;

    public ServicioController(
            ServicioNailStudioRepository servicios,
            CategoriaNailStudioRepository categorias) {
        this.servicios = servicios;
        this.categorias = categorias;
    }

    @GetMapping
    public List<ServicioResponse> listar(@RequestParam(defaultValue = "false") boolean includeInactive) {
        return servicios.findAll().stream()
                .filter(service -> includeInactive || !"Inactivo".equalsIgnoreCase(service.getEstado()))
                .map(this::response).toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<ServicioResponse> obtener(@PathVariable String id) {
        return servicios.findById(id)
                .filter(servicio -> !"Inactivo".equalsIgnoreCase(servicio.getEstado()))
                .map(this::response)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/category/{categoryId}")
    public List<ServicioResponse> porCategoria(@PathVariable String categoryId) {
        return servicios.findByCategoriaIdAndEstadoNotIgnoreCase(categoryId, "Inactivo")
                .stream().map(this::response).toList();
    }

    @SecurityRequirement(name = "BearerAuth")
    @PostMapping
    public ResponseEntity<ServicioResponse> crear(@RequestBody ServicioRequest request) {
        ServicioNailStudio servicio = convertir(request, new ServicioNailStudio());
        servicio.setId(crearId(request.name()));
        return ResponseEntity.status(HttpStatus.CREATED).body(response(servicios.save(servicio)));
    }

    @SecurityRequirement(name = "BearerAuth")
    @PutMapping("/{id}")
    public ResponseEntity<ServicioResponse> actualizar(
            @PathVariable String id,
            @RequestBody ServicioRequest request) {
        return servicios.findById(id)
                .map(existente -> {
                    convertir(request, existente);
                    return ResponseEntity.ok(response(servicios.save(existente)));
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @SecurityRequirement(name = "BearerAuth")
    @PutMapping("/{id}/status")
    public ResponseEntity<ServicioResponse> cambiarEstado(
            @PathVariable String id,
            @RequestBody StatusRequest request) {
        return servicios.findById(id)
                .map(servicio -> {
                    servicio.setEstado(request.isActive() ? "Disponible" : "Inactivo");
                    return ResponseEntity.ok(response(servicios.save(servicio)));
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @SecurityRequirement(name = "BearerAuth")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable String id) {
        if (!servicios.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        servicios.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> errorValidacion(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(exception.getMessage());
    }

    private ServicioResponse response(ServicioNailStudio servicio) {
        String categoryName = categorias.findById(servicio.getCategoriaId())
                .map(categoria -> categoria.getNombre())
                .orElseThrow(() -> new IllegalStateException("El servicio referencia una categoría inexistente."));
        return ServicioResponse.desde(servicio, categoryName);
    }

    private ServicioNailStudio convertir(ServicioRequest request, ServicioNailStudio servicio) {
        if (request == null || request.name() == null || request.name().isBlank()
                || request.description() == null || request.description().isBlank()
                || request.fullDescription() == null || request.fullDescription().isBlank()
                || request.image() == null || request.image().isBlank()
                || request.categoryId() == null || request.durationMinutes() == null
                || request.durationMinutes() <= 0 || request.price() == null || request.price() <= 0) {
            throw new IllegalArgumentException("Completa los datos del servicio con valores válidos.");
        }
        if (!categorias.existsById(request.categoryId())) {
            throw new IllegalArgumentException("La categoría indicada no existe.");
        }

        servicio.setNombre(request.name().trim());
        servicio.setDescripcion(request.description().trim());
        servicio.setDescripcionCompleta(request.fullDescription().trim());
        servicio.setDuracionMinutos(request.durationMinutes());
        servicio.setPrecio(request.price());
        servicio.setImagen(request.image().trim());
        servicio.setCategoriaId(request.categoryId());
        servicio.setCaracteristicas(request.features() == null ? List.of() : List.copyOf(request.features()));
        servicio.setEstado("Inactivo".equalsIgnoreCase(request.status()) ? "Inactivo" : "Disponible");
        return servicio;
    }

    private String crearId(String name) {
        String base = Normalizer.normalize(name.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (base.isBlank()) {
            throw new IllegalArgumentException("El nombre del servicio es obligatorio.");
        }
        String id = base;
        int suffix = 2;
        while (servicios.existsById(id)) {
            id = base + "-" + suffix++;
        }
        return id;
    }

    public record StatusRequest(boolean isActive) {
    }
}
