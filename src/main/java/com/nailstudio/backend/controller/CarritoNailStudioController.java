package com.nailstudio.backend.controller;

import com.nailstudio.backend.model.CarritoNailStudio;
import com.nailstudio.backend.model.Cliente;
import com.nailstudio.backend.model.ServicioNailStudio;
import com.nailstudio.backend.repository.CarritoNailStudioRepository;
import com.nailstudio.backend.repository.ClienteRepository;
import com.nailstudio.backend.repository.ServicioNailStudioRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/v1/cart")
public class CarritoNailStudioController {

    private final CarritoNailStudioRepository carts;
    private final ClienteRepository customers;
    private final ServicioNailStudioRepository services;

    public CarritoNailStudioController(
            CarritoNailStudioRepository carts,
            ClienteRepository customers,
            ServicioNailStudioRepository services) {
        this.carts = carts;
        this.customers = customers;
        this.services = services;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<CartItemResponse> obtener(Authentication authentication) {
        return carts.findByCliente_Id(customerId(authentication))
                .map(cart -> cart.getItems().stream()
                        .map(CarritoNailStudio.ServicioCarrito::getServicioId)
                        .map(this::availableService)
                        .map(CartItemResponse::from)
                        .toList())
                .orElseGet(List::of);
    }

    @PutMapping
    @Transactional
    public List<CartItemResponse> reemplazar(
            Authentication authentication,
            @RequestBody CartRequest request) {
        if (request == null || request.items() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La lista de servicios es obligatoria.");
        }

        Long customerId = customerId(authentication);
        List<String> serviceIds = request.items().stream()
                .map(CartItemRequest::id)
                .peek(id -> {
                    if (id == null || id.isBlank()) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada servicio necesita un identificador.");
                    }
                })
                .map(String::trim)
                .distinct()
                .toList();

        List<ServicioNailStudio> availableServices = serviceIds.stream()
                .map(this::availableService)
                .toList();

        if (serviceIds.isEmpty()) {
            carts.findByCliente_Id(customerId).ifPresent(carts::delete);
            return List.of();
        }

        CarritoNailStudio cart = carts.findByCliente_Id(customerId).orElseGet(() -> {
            Cliente customer = customers.findById(customerId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "La cuenta ya no existe."));
            CarritoNailStudio newCart = new CarritoNailStudio();
            newCart.setCliente(customer);
            return newCart;
        });
        cart.setItems(serviceIds.stream().map(CarritoNailStudio.ServicioCarrito::new).toList());
        carts.save(cart);
        return availableServices.stream().map(CartItemResponse::from).toList();
    }

    @DeleteMapping
    @Transactional
    public void vaciar(Authentication authentication) {
        carts.findByCliente_Id(customerId(authentication)).ifPresent(carts::delete);
    }

    private Long customerId(Authentication authentication) {
        try {
            return Long.parseLong(authentication.getName());
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "La sesión de cliente no es válida.");
        }
    }

    private ServicioNailStudio availableService(String id) {
        return services.findById(id)
                .filter(service -> !"Inactivo".equalsIgnoreCase(service.getEstado()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Un servicio del carrito ya no está disponible."));
    }

    public record CartRequest(List<CartItemRequest> items) {
    }

    public record CartItemRequest(String id) {
    }

    public record CartItemResponse(String id, String name, Integer price, Integer durationMinutes) {
        static CartItemResponse from(ServicioNailStudio service) {
            return new CartItemResponse(
                    service.getId(), service.getNombre(), service.getPrecio(), service.getDuracionMinutos());
        }
    }
}
