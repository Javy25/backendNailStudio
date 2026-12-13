package com.nailstudio.backend;

import com.nailstudio.backend.model.CategoriaNailStudio;
import com.nailstudio.backend.model.ServicioNailStudio;
import com.nailstudio.backend.model.PromocionNailStudio;
import com.nailstudio.backend.repository.CategoriaNailStudioRepository;
import com.nailstudio.backend.repository.PromocionNailStudioRepository;
import com.nailstudio.backend.repository.ServicioNailStudioRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
public class NailStudioDataLoader {

    @Bean
    CommandLineRunner loadNailStudioCatalog(
            CategoriaNailStudioRepository categories,
            ServicioNailStudioRepository services,
            PromocionNailStudioRepository promotions) {
        return args -> {
            if (categories.count() == 0) {
                categories.saveAll(List.of(
                        new CategoriaNailStudio("manicure", "Manicure", "Cuidado, esmaltado y diseño para tus manos."),
                        new CategoriaNailStudio("pedicure", "Pedicure", "Servicios de cuidado estético para tus pies."),
                        new CategoriaNailStudio("adicionales", "Servicios adicionales", "Retoques y cuidados complementarios para tus uñas.")
                ));
            }

            if (services.count() == 0) {
                services.saveAll(List.of(
                        service("manicure-tradicional", "Manicure tradicional", "Limpieza, limado y esmaltado clásico para un acabado prolijo.", 45, 18000, "manicure", "/images/manicure-detail.jpg", List.of("Preparación de uñas", "Hidratación de manos", "Acabado personalizado")),
                        service("manicure-permanente", "Manicure permanente", "Esmaltado permanente con preparación y cuidado de uñas.", 75, 26000, "manicure", "/images/hero-manicure.jpg", List.of("Preparación de cutículas", "Esmaltado permanente", "Hidratación final")),
                        service("unas-acrilicas", "Uñas acrílicas", "Extensión y estructura acrílica con forma personalizada.", 120, 38000, "manicure", "/images/nail-care.jpg", List.of("Extensión de uñas", "Elección de forma", "Esmaltado de color")),
                        service("unas-polygel", "Uñas de polygel", "Extensión ligera con acabado pulido y forma a elección.", 120, 36000, "manicure", "/images/manicure-detail.jpg", List.of("Extensión en polygel", "Forma a elección", "Esmaltado de color")),
                        service("kapping-gel", "Kapping gel", "Refuerzo de la uña natural con una capa de gel.", 90, 28000, "manicure", "/images/manicure-detail.jpg", List.of("Refuerzo de uña natural", "Nivelación", "Esmaltado de color")),
                        service("nail-art", "Nail art", "Detalles decorativos para personalizar tu esmaltado.", 40, 12000, "manicure", "/images/nail-care.jpg", List.of("Diseño personalizado", "Detalles a elección", "Aplicación en uñas seleccionadas")),
                        service("manicure-rusa", "Manicure rusa", "Preparación detallada de cutícula y acabado de precisión.", 90, 30000, "manicure", "/images/hero-manicure.jpg", List.of("Preparación detallada", "Limpieza de cutícula", "Esmaltado de precisión")),
                        service("pedicure-permanente", "Pedicure permanente", "Cuidado estético de pies con esmaltado permanente.", 75, 28000, "pedicure", "/images/pedicure-feet.jpg", List.of("Preparación de uñas", "Cuidado de pies", "Acabado personalizado")),
                        service("pedicure-spa", "Pedicure spa", "Un momento de cuidado para pies con exfoliación e hidratación.", 90, 34000, "pedicure", "/images/pedicure-feet.jpg", List.of("Exfoliación", "Hidratación", "Cuidado de uñas")),
                        service("pedicure-estetica", "Pedicure estética", "Limpieza, limado y esmaltado para el cuidado estético de los pies.", 60, 22000, "pedicure", "/images/pedicure-feet.jpg", List.of("Limpieza y limado", "Cuidado de uñas", "Esmaltado clásico")),
                        service("retiro-esmalte-extensiones", "Retiro de esmalte o extensiones", "Retiro cuidadoso del producto anterior y preparación de la uña.", 30, 9000, "adicionales", "/images/manicure-detail.jpg", List.of("Retiro controlado", "Limpieza de residuos", "Preparación de la uña")),
                        service("reparacion-unas", "Reparación de uñas", "Reparación puntual de una uña natural o extensión.", 30, 7000, "adicionales", "/images/nail-care.jpg", List.of("Evaluación de la uña", "Reparación localizada", "Terminación uniforme"))
                ));
            }

            seedPromotion(promotions, promotion(
                    "momento-manicure", "Momento manicure",
                    "Elige uno de estos cinco servicios y reserva con descuento.",
                    "/images/manicure-detail.jpg", 22000, 18000, 18, serviceDiscounts()));
            seedPromotion(promotions, promotion(
                    "cuidado-completo", "Cuidado completo",
                    "Elige uno de estos cinco servicios y reserva con descuento.",
                    "/images/nail-care.jpg", 32000, 26000, 19, serviceDiscounts()));
        };
    }

    private void seedPromotion(PromocionNailStudioRepository promotions, PromocionNailStudio seed) {
        promotions.findById(seed.getId()).ifPresentOrElse(existing -> {
            if (existing.getDescuentosPorServicio() == null || existing.getDescuentosPorServicio().isEmpty()) {
                existing.setDescuentosPorServicio(seed.getDescuentosPorServicio());
                existing.setDescripcion(seed.getDescripcion());
                promotions.save(existing);
            }
        }, () -> promotions.save(seed));
    }

    private PromocionNailStudio promotion(
            String id, String name, String description, String image, int originalPrice, int salePrice, int discount,
            Map<String, Integer> serviceDiscounts) {
        PromocionNailStudio promotion = new PromocionNailStudio();
        promotion.setId(id);
        promotion.setNombre(name);
        promotion.setDescripcion(description);
        promotion.setImagen(image);
        promotion.setPrecioOriginal(originalPrice);
        promotion.setPrecioPromocional(salePrice);
        promotion.setPorcentajeDescuento(discount);
        promotion.setFechaInicio(java.time.LocalDate.of(2026, 1, 1));
        promotion.setFechaFin(java.time.LocalDate.of(2026, 12, 31));
        promotion.setEstado("Activa");
        promotion.setDescuentosPorServicio(new LinkedHashMap<>(serviceDiscounts));
        return promotion;
    }

    private Map<String, Integer> serviceDiscounts() {
        return new LinkedHashMap<>(Map.of(
                "reparacion-unas", 5,
                "kapping-gel", 15,
                "manicure-rusa", 15,
                "nail-art", 5,
                "unas-polygel", 20));
    }

    private ServicioNailStudio service(
            String id, String name, String description, int duration, int price,
            String category, String image, List<String> features) {
        ServicioNailStudio service = new ServicioNailStudio();
        service.setId(id);
        service.setNombre(name);
        service.setDescripcion(description);
        service.setDescripcionCompleta(description);
        service.setDuracionMinutos(duration);
        service.setPrecio(price);
        service.setImagen(image);
        service.setCategoriaId(category);
        service.setCaracteristicas(features);
        service.setEstado("Disponible");
        return service;
    }
}
