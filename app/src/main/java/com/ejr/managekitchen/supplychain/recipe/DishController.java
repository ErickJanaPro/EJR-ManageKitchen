package com.ejr.managekitchen.supplychain.recipe;

import com.ejr.managekitchen.supplychain.recipe.dto.DishRequest;
import com.ejr.managekitchen.supplychain.recipe.dto.DishResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Lecture : ADMIN et CUISINIER. Modification : ADMIN uniquement. */
@RestController
@RequestMapping("/api/dishes")
@PreAuthorize("hasRole('ADMIN')")
public class DishController {

    private final DishService service;

    public DishController(DishService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','CUISINIER')")
    public List<DishResponse> list() {
        return service.findAll();
    }

    /** Plats actifs dont le stock couvre au moins une portion. */
    @GetMapping("/menu")
    @PreAuthorize("hasAnyRole('ADMIN','CUISINIER')")
    public List<DishResponse> menu() {
        return service.availableMenu();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CUISINIER')")
    public DishResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DishResponse create(@Valid @RequestBody DishRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public DishResponse update(@PathVariable Long id, @Valid @RequestBody DishRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
