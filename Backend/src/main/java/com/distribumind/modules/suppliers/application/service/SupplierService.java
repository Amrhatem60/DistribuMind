package com.distribumind.modules.suppliers.application.service;

import com.distribumind.shared.exception.*;
import com.distribumind.modules.suppliers.presentation.dto.SupplierRequests.SupplierRequest;
import com.distribumind.modules.suppliers.presentation.dto.SupplierResponse;
import com.distribumind.modules.suppliers.domain.model.Supplier;
import com.distribumind.modules.suppliers.infrastructure.persistence.repository.SupplierRepository;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service @Transactional
public class SupplierService {
    private final SupplierRepository repository;
    public SupplierService(SupplierRepository repository){this.repository=repository;}
    public SupplierResponse create(SupplierRequest r){
        String tax=clean(r.taxNumber());
        if(tax!=null && repository.existsByTaxNumberIgnoreCase(tax)) throw new ConflictException("Supplier tax number already exists");
        return toResponse(repository.save(new Supplier(r.name().trim(),clean(r.contactPerson()),clean(r.email()),clean(r.phone()),clean(r.address()),tax)));
    }
    @Transactional(readOnly=true) public Page<SupplierResponse> list(String q,Pageable pageable){
        Page<Supplier> page=(q==null||q.isBlank())?repository.findAll(pageable):repository.findByNameContainingIgnoreCaseOrContactPersonContainingIgnoreCaseOrEmailContainingIgnoreCase(q,q,q,pageable);
        return page.map(this::toResponse);
    }
    @Transactional(readOnly=true) public SupplierResponse get(UUID id){return toResponse(find(id));}
    public SupplierResponse update(UUID id,SupplierRequest r){
        Supplier s=find(id); String tax=clean(r.taxNumber());
        if(tax!=null && repository.existsByTaxNumberIgnoreCaseAndIdNot(tax,id)) throw new ConflictException("Supplier tax number already exists");
        s.update(r.name().trim(),clean(r.contactPerson()),clean(r.email()),clean(r.phone()),clean(r.address()),tax);
        return toResponse(s);
    }
    public SupplierResponse setStatus(UUID id,boolean active){Supplier s=find(id);s.setActive(active);return toResponse(s);}
    private Supplier find(UUID id){return repository.findById(id).orElseThrow(()->new NotFoundException("Supplier not found"));}
    private String clean(String value){return value==null||value.isBlank()?null:value.trim();}
    private SupplierResponse toResponse(Supplier s){return new SupplierResponse(s.getId(),s.getName(),s.getContactPerson(),s.getEmail(),s.getPhone(),s.getAddress(),s.getTaxNumber(),s.isActive(),s.getCreatedAt(),s.getUpdatedAt());}
}
