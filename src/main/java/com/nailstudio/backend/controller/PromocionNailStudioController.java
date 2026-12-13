package com.nailstudio.backend.controller;

import com.nailstudio.backend.model.PromocionNailStudio;
import com.nailstudio.backend.model.ServicioNailStudio;
import com.nailstudio.backend.repository.PromocionNailStudioRepository;
import com.nailstudio.backend.repository.ServicioNailStudioRepository;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.text.Normalizer;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashMap;

@RestController
@RequestMapping("/api/v1/promotions")
public class PromocionNailStudioController {

    private final PromocionNailStudioRepository promotions;
    private final ServicioNailStudioRepository services;

    public PromocionNailStudioController(
            PromocionNailStudioRepository promotions,
            ServicioNailStudioRepository services) {
        this.promotions = promotions;
        this.services = services;
    }

    @GetMapping
    public List<PromotionResponse> listar(@RequestParam(defaultValue = "false") boolean includeInactive) {
        return promotions.findAll().stream()
                .filter(promotion -> includeInactive || !"Inactiva".equalsIgnoreCase(promotion.getEstado()))
                .map(this::response)
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<PromotionResponse> obtener(
            @PathVariable String id,
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        return promotions.findById(id)
                .filter(promotion -> includeInactive || !"Inactiva".equalsIgnoreCase(promotion.getEstado()))
                .map(this::response)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @SecurityRequirement(name = "BearerAuth")
    @PostMapping
    public ResponseEntity<PromotionResponse> crear(@RequestBody PromotionRequest request) {
        validar(request);
        PromocionNailStudio promotion = from(request);
        String base = slug(request.name());
        String id = base;
        int suffix = 2;
        while (promotions.existsById(id)) {
            id = base + "-" + suffix++;
        }
        promotion.setId(id);
        return ResponseEntity.status(HttpStatus.CREATED).body(response(promotions.save(promotion)));
    }

    @SecurityRequirement(name = "BearerAuth")
    @PutMapping("/{id}")
    public ResponseEntity<PromotionResponse> actualizar(@PathVariable String id, @RequestBody PromotionRequest request) {
        validar(request);
        return promotions.findById(id).map(existing -> {
            PromocionNailStudio updated = from(request);
            updated.setId(id);
            return ResponseEntity.ok(response(promotions.save(updated)));
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @SecurityRequirement(name = "BearerAuth")
    @PutMapping("/{id}/status")
    public ResponseEntity<PromotionResponse> cambiarEstado(
            @PathVariable String id, @RequestBody StatusRequest request) {
        return promotions.findById(id).map(promotion -> {
            promotion.setEstado(request.isActive() ? "Activa" : "Inactiva");
            return ResponseEntity.ok(response(promotions.save(promotion)));
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @SecurityRequirement(name = "BearerAuth")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable String id) {
        if (!promotions.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        promotions.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> errorValidacion(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(exception.getMessage());
    }

    private void validar(PromotionRequest request) {
        if (request == null || request.name() == null || request.name().isBlank()
                || request.description() == null || request.description().isBlank()
                || request.image() == null || request.image().isBlank()
                || request.originalPrice() == null || request.promotionalPrice() == null
                || request.originalPrice() <= 0 || request.promotionalPrice() <= 0
                || request.promotionalPrice() > request.originalPrice()
                || request.startDate() == null || request.endDate() == null
                || LocalDate.parse(request.endDate()).isBefore(LocalDate.parse(request.startDate()))
                || request.serviceDiscounts() == null || request.serviceDiscounts().isEmpty()) {
            throw new IllegalArgumentException("Completa la promoción con precios y fechas válidos.");
        }
        for (Map.Entry<String, Integer> entry : request.serviceDiscounts().entrySet()) {
            ServicioNailStudio service = entry.getKey() == null
                    ? null
                    : services.findById(entry.getKey()).orElse(null);
            if (service == null || "Inactivo".equalsIgnoreCase(service.getEstado())
                    || entry.getValue() == null || !Set.of(5, 15, 20).contains(entry.getValue())) {
                throw new IllegalArgumentException("Asocia servicios disponibles con descuentos de 5%, 15% o 20%.");
            }
        }
    }

    private PromocionNailStudio from(PromotionRequest request) {
        PromocionNailStudio promotion = new PromocionNailStudio();
        promotion.setNombre(request.name().trim());
        promotion.setDescripcion(request.description().trim());
        promotion.setImagen(request.image().trim());
        promotion.setPrecioOriginal(request.originalPrice());
        promotion.setPrecioPromocional(request.promotionalPrice());
        promotion.setPorcentajeDescuento(
                (int) Math.round((request.originalPrice() - request.promotionalPrice()) * 100.0 / request.originalPrice()));
        promotion.setFechaInicio(LocalDate.parse(request.startDate()));
        promotion.setFechaFin(LocalDate.parse(request.endDate()));
        promotion.setEstado(request.status() == null ? "Activa" : request.status());
        promotion.setDescuentosPorServicio(new LinkedHashMap<>(request.serviceDiscounts()));
        return promotion;
    }

    private PromotionResponse response(PromocionNailStudio promotion) {
        return new PromotionResponse(
                promotion.getId(), promotion.getNombre(), promotion.getDescripcion(), promotion.getImagen(),
                promotion.getPrecioOriginal(), promotion.getPrecioPromocional(), promotion.getPorcentajeDescuento(),
                promotion.getFechaInicio().toString(), promotion.getFechaFin().toString(), promotion.getEstado(),
                promotion.getDescuentosPorServicio());
    }

    private String slug(String name) {
        return Normalizer.normalize(name.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
    }

    public record PromotionRequest(
            String name, String description, String image, Integer originalPrice,
            Integer promotionalPrice, Integer discountPercent, String startDate, String endDate, String status,
            Map<String, Integer> serviceDiscounts) {
    }

    public record PromotionResponse(
            String id, String name, String description, String image, Integer originalPrice,
            Integer promotionalPrice, Integer discountPercent, String startDate, String endDate, String status,
            Map<String, Integer> serviceDiscounts) {
    }

    public record StatusRequest(boolean isActive) {
    }
}
