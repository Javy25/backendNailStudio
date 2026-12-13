package com.nailstudio.backend.controller;

import com.nailstudio.backend.model.CategoriaNailStudio;
import com.nailstudio.backend.repository.CategoriaNailStudioRepository;
import com.nailstudio.backend.repository.ServicioNailStudioRepository;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoriaNailStudioController {

    private final CategoriaNailStudioRepository categorias;
    private final ServicioNailStudioRepository servicios;

    public CategoriaNailStudioController(
            CategoriaNailStudioRepository categorias,
            ServicioNailStudioRepository servicios) {
        this.categorias = categorias;
        this.servicios = servicios;
    }

    @GetMapping
    public List<CategoryResponse> listar() {
        return categorias.findAll().stream()
                .map(item -> new CategoryResponse(item.getId(), item.getNombre(), item.getDescripcion()))
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<CategoryResponse> obtener(@PathVariable String id) {
        return categorias.findById(id)
                .map(item -> ResponseEntity.ok(new CategoryResponse(item.getId(), item.getNombre(), item.getDescripcion())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @SecurityRequirement(name = "BearerAuth")
    @PostMapping
    public ResponseEntity<CategoryResponse> crear(@RequestBody CategoryRequest request) {
        validar(request);
        String base = slug(request.name());
        String id = base;
        int suffix = 2;
        while (categorias.existsById(id)) {
            id = base + "-" + suffix++;
        }
        CategoriaNailStudio saved = categorias.save(new CategoriaNailStudio(id, request.name().trim(), limpio(request.description())));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new CategoryResponse(saved.getId(), saved.getNombre(), saved.getDescripcion()));
    }

    @SecurityRequirement(name = "BearerAuth")
    @PutMapping("/{id}")
    public ResponseEntity<CategoryResponse> actualizar(@PathVariable String id, @RequestBody CategoryRequest request) {
        validar(request);
        return categorias.findById(id).map(category -> {
            category.setNombre(request.name().trim());
            category.setDescripcion(limpio(request.description()));
            CategoriaNailStudio saved = categorias.save(category);
            return ResponseEntity.ok(new CategoryResponse(saved.getId(), saved.getNombre(), saved.getDescripcion()));
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @SecurityRequirement(name = "BearerAuth")
    @PutMapping("/{id}/name")
    public ResponseEntity<Void> actualizarNombre(@PathVariable String id, @RequestBody NameRequest request) {
        if (request.name() == null || request.name().isBlank()) {
            throw new IllegalArgumentException("El nombre de la categoría es obligatorio.");
        }
        return categorias.findById(id).map(category -> {
            category.setNombre(request.name().trim());
            categorias.save(category);
            return ResponseEntity.noContent().<Void>build();
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @SecurityRequirement(name = "BearerAuth")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable String id) {
        if (!categorias.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        if (servicios.findAll().stream().anyMatch(service -> id.equals(service.getCategoriaId()))) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
        categorias.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private void validar(CategoryRequest request) {
        if (request == null || request.name() == null || request.name().isBlank()) {
            throw new IllegalArgumentException("El nombre de la categoría es obligatorio.");
        }
    }

    private String limpio(String value) {
        return value == null ? null : value.trim();
    }

    private String slug(String value) {
        String id = Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        return id.isBlank() ? "categoria" : id;
    }

    public record CategoryRequest(String name, String description) {
    }

    public record NameRequest(String name) {
    }

    public record CategoryResponse(String id, String name, String description) {
    }
}
