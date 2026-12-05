package com.distribumind.modules.catalog.application.service;

import com.distribumind.shared.exception.ConflictException;
import com.distribumind.modules.catalog.presentation.dto.CatalogRequests.UnitRequest;
import com.distribumind.modules.catalog.domain.model.Unit;
import com.distribumind.modules.catalog.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CatalogServiceTest {
 @Test void rejectsDuplicateUnitCode(){
  UnitRepository units=mock(UnitRepository.class); CategoryRepository categories=mock(CategoryRepository.class); ProductRepository products=mock(ProductRepository.class);
  when(units.existsByCodeIgnoreCase("PCS")).thenReturn(true);
  CatalogService service=new CatalogService(units,categories,products);
  assertThrows(ConflictException.class,()->service.createUnit(new UnitRequest("PCS","Pieces",false)));
  verify(units,never()).save(any(Unit.class));
 }
}
