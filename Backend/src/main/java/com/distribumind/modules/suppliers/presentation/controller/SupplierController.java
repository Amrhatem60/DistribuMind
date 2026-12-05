package com.distribumind.modules.suppliers.presentation.controller;

import com.distribumind.modules.suppliers.presentation.dto.SupplierRequests.*;
import com.distribumind.modules.suppliers.presentation.dto.SupplierResponse;
import com.distribumind.modules.suppliers.application.service.SupplierService;
import jakarta.validation.Valid;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController @RequestMapping("/api/v1/suppliers")
public class SupplierController {
    private final SupplierService service;
    public SupplierController(SupplierService service){this.service=service;}
    @GetMapping public Page<SupplierResponse> list(@RequestParam(required=false) String q,@PageableDefault(size=20,sort="name") Pageable pageable){return service.list(q,pageable);}
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public SupplierResponse create(@Valid @RequestBody SupplierRequest r){return service.create(r);}
    @GetMapping("/{id}") public SupplierResponse get(@PathVariable UUID id){return service.get(id);}
    @PutMapping("/{id}") public SupplierResponse update(@PathVariable UUID id,@Valid @RequestBody SupplierRequest r){return service.update(id,r);}
    @PatchMapping("/{id}/status") public SupplierResponse status(@PathVariable UUID id,@Valid @RequestBody SupplierStatusRequest r){return service.setStatus(id,r.active());}
}
