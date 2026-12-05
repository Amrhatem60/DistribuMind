// package com.distribumind.modules.catalog.presentation.controller;
// import com.distribumind.modules.catalog.presentation.dto.CatalogRequests.*;
// import com.distribumind.modules.catalog.presentation.dto.CatalogResponses.*;
// import com.distribumind.modules.catalog.application.service.CatalogService;
// import jakarta.validation.Valid;
// import org.springframework.data.domain.*;
// import org.springframework.http.HttpStatus;
// import org.springframework.web.bind.annotation.*;
// import java.util.*;

// @RestController @RequestMapping("/api/v1")
// public class CatalogController {
//  private final CatalogService service; public CatalogController(CatalogService service){this.service=service;}
//  @GetMapping("/units") public List<UnitResponse> units(){return service.getUnits();}
//  @PostMapping("/units") @ResponseStatus(HttpStatus.CREATED) public UnitResponse createUnit(@Valid @RequestBody UnitRequest r){return service.createUnit(r);}
//  @GetMapping("/categories") public List<CategoryResponse> categories(){return service.getCategories();}
//  @PostMapping("/categories") @ResponseStatus(HttpStatus.CREATED) public CategoryResponse createCategory(@Valid @RequestBody CategoryRequest r){return service.createCategory(r);}
//  @PatchMapping("/categories/{id}") public CategoryResponse updateCategory(@PathVariable UUID id,@Valid @RequestBody CategoryRequest r){return service.updateCategory(id,r);}
//  @PatchMapping("/categories/{id}/status") public CategoryResponse categoryStatus(@PathVariable UUID id,@RequestParam boolean active){return service.setCategoryStatus(id,active);}
//  @GetMapping("/products") public Page<ProductResponse> products(@RequestParam(required=false) String q,@PageableDefault(size=20,sort="name") Pageable pageable){return service.getProducts(q,pageable);}
//  @PostMapping("/products") @ResponseStatus(HttpStatus.CREATED) public ProductResponse createProduct(@Valid @RequestBody ProductRequest r){return service.createProduct(r);}
//  @GetMapping("/products/{id}") public ProductResponse product(@PathVariable UUID id){return service.getProduct(id);}
//  @PatchMapping("/products/{id}") public ProductResponse updateProduct(@PathVariable UUID id,@Valid @RequestBody ProductRequest r){return service.updateProduct(id,r);}
//  @PatchMapping("/products/{id}/status") public ProductResponse productStatus(@PathVariable UUID id,@Valid @RequestBody StatusRequest r){return service.setProductStatus(id,r.status());}
// }




package com.distribumind.modules.catalog.presentation.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.distribumind.modules.catalog.application.service.CatalogService;
import com.distribumind.modules.catalog.presentation.dto.CatalogRequests.*;
import com.distribumind.modules.catalog.presentation.dto.CatalogRequests.CategoryRequest;
import com.distribumind.modules.catalog.presentation.dto.CatalogRequests.ProductRequest;
import com.distribumind.modules.catalog.presentation.dto.CatalogRequests.StatusRequest;
import com.distribumind.modules.catalog.presentation.dto.CatalogRequests.UnitRequest;
import com.distribumind.modules.catalog.presentation.dto.CatalogResponses.*;
import com.distribumind.modules.catalog.presentation.dto.CatalogResponses.CategoryResponse;
import com.distribumind.modules.catalog.presentation.dto.CatalogResponses.ProductResponse;
import com.distribumind.modules.catalog.presentation.dto.CatalogResponses.UnitResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
public class CatalogController {

    private final CatalogService service;

    public CatalogController(CatalogService service) {
        this.service = service;
    }

    // =========================
    // UNITS
    // =========================

    @GetMapping("/units")
    public List<UnitResponse> units() {
        return service.getUnits();
    }

    @PostMapping("/units")
    @ResponseStatus(HttpStatus.CREATED)
    public UnitResponse createUnit(
            @Valid @RequestBody UnitRequest request
    ) {
        return service.createUnit(request);
    }

    // =========================
    // CATEGORIES
    // =========================

    @GetMapping("/categories")
    public List<CategoryResponse> categories() {
        return service.getCategories();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponse createCategory(
            @Valid @RequestBody CategoryRequest request
    ) {
        return service.createCategory(request);
    }

    @PatchMapping("/categories/{id}")
    public CategoryResponse updateCategory(
            @PathVariable UUID id,
            @Valid @RequestBody CategoryRequest request
    ) {
        return service.updateCategory(id, request);
    }

    @PatchMapping("/categories/{id}/status")
    public CategoryResponse categoryStatus(
            @PathVariable UUID id,
            @RequestParam boolean active
    ) {
        return service.setCategoryStatus(id, active);
    }

    // =========================
    // PRODUCTS
    // =========================

    @GetMapping("/products")
    public Page<ProductResponse> products(

            @RequestParam(required = false)
            String q,

            @PageableDefault(
                    size = 20,
                    sort = "name",
                    direction = Sort.Direction.ASC
            )
            Pageable pageable

    ) {
        return service.getProducts(q, pageable);
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponse createProduct(
            @Valid @RequestBody ProductRequest request
    ) {
        return service.createProduct(request);
    }

    @GetMapping("/products/{id}")
    public ProductResponse product(
            @PathVariable UUID id
    ) {
        return service.getProduct(id);
    }

    @PatchMapping("/products/{id}")
    public ProductResponse updateProduct(
            @PathVariable UUID id,
            @Valid @RequestBody ProductRequest request
    ) {
        return service.updateProduct(id, request);
    }

    @PatchMapping("/products/{id}/status")
    public ProductResponse productStatus(
            @PathVariable UUID id,
            @Valid @RequestBody StatusRequest request
    ) {
        return service.setProductStatus(
                id,
                request.status()
        );
    }
}
