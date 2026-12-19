// package com.distribumind.modules.catalog.application.service;

// import com.distribumind.shared.exception.*;
// import com.distribumind.modules.catalog.presentation.dto.CatalogRequests.*;
// import com.distribumind.modules.catalog.presentation.dto.CatalogResponses.*;
// import com.distribumind.modules.catalog.domain.model.*;
// import com.distribumind.modules.catalog.infrastructure.persistence.repository.*;
// import org.springframework.data.domain.*;
// import org.springframework.stereotype.Service;
// import org.springframework.transaction.annotation.Transactional;
// import java.util.*;

// @Service
// @Transactional
// public class CatalogService {
//   private final UnitRepository units; private final CategoryRepository categories; private final ProductRepository products;
//   public CatalogService(UnitRepository units,CategoryRepository categories,ProductRepository products){this.units=units;this.categories=categories;this.products=products;}

//   public UnitResponse createUnit(UnitRequest r){if(units.existsByCodeIgnoreCase(r.code()))throw new ConflictException("Unit code already exists");Unit u=units.save(new Unit(r.code().trim().toUpperCase(),r.name().trim(),r.allowsDecimal()));return toUnit(u);}
//   @Transactional(readOnly=true) public List<UnitResponse> getUnits(){return units.findAll(Sort.by("name")).stream().map(this::toUnit).toList();}

//   public CategoryResponse createCategory(CategoryRequest r){Category parent=r.parentId()==null?null:categories.findById(r.parentId()).orElseThrow(()->new NotFoundException("Parent category not found"));if(parent!=null&&!parent.isActive())throw new ConflictException("Cannot use an inactive parent category");return toCategory(categories.save(new Category(r.name().trim(),r.description(),parent)));}
//   @Transactional(readOnly=true) public List<CategoryResponse> getCategories(){return categories.findAll(Sort.by("name")).stream().map(this::toCategory).toList();}
//   public CategoryResponse updateCategory(UUID id,CategoryRequest r){Category c=categories.findById(id).orElseThrow(()->new NotFoundException("Category not found"));Category parent=r.parentId()==null?null:categories.findById(r.parentId()).orElseThrow(()->new NotFoundException("Parent category not found"));if(parent!=null&&(parent.getId().equals(id)||!parent.isActive()))throw new ConflictException("Invalid parent category");c.update(r.name().trim(),r.description(),parent);return toCategory(c);}
//   public CategoryResponse setCategoryStatus(UUID id,boolean active){Category c=categories.findById(id).orElseThrow(()->new NotFoundException("Category not found"));c.setActive(active);return toCategory(c);}

//   public ProductResponse createProduct(ProductRequest r){if(products.existsBySkuIgnoreCase(r.sku()))throw new ConflictException("SKU already exists");Category c=categories.findById(r.categoryId()).orElseThrow(()->new NotFoundException("Category not found"));Unit u=units.findById(r.unitId()).orElseThrow(()->new NotFoundException("Unit not found"));if(!c.isActive())throw new ConflictException("Cannot assign an inactive category");Product p=new Product(r.name().trim(),r.sku().trim().toUpperCase(),r.description(),c,u,r.weight(),r.volume());return toProduct(products.save(p));}
//   @Transactional(readOnly=true) public Page<ProductResponse> getProducts(String q,Pageable pageable){Page<Product> page=(q==null||q.isBlank())?products.findAll(pageable):products.findByNameContainingIgnoreCaseOrSkuContainingIgnoreCase(q,q,pageable);return page.map(this::toProduct);}
//   @Transactional(readOnly=true) public ProductResponse getProduct(UUID id){return toProduct(products.findById(id).orElseThrow(()->new NotFoundException("Product not found")));}
//   public ProductResponse updateProduct(UUID id,ProductRequest r){Product p=products.findById(id).orElseThrow(()->new NotFoundException("Product not found"));Category c=categories.findById(r.categoryId()).orElseThrow(()->new NotFoundException("Category not found"));Unit u=units.findById(r.unitId()).orElseThrow(()->new NotFoundException("Unit not found"));if(!c.isActive())throw new ConflictException("Cannot assign an inactive category");if(products.existsBySkuIgnoreCaseAndIdNot(r.sku(),id))throw new ConflictException("SKU already exists");p.update(r.name().trim(),r.sku().trim().toUpperCase(),r.description(),c,u,r.weight(),r.volume());return toProduct(p);}
//   public ProductResponse setProductStatus(UUID id,String status){Product p=products.findById(id).orElseThrow(()->new NotFoundException("Product not found"));p.setStatus(status);return toProduct(p);}
//   private UnitResponse toUnit(Unit u){return new UnitResponse(u.getId(),u.getCode(),u.getName(),u.isAllowsDecimal());}
//   private CategoryResponse toCategory(Category c){return new CategoryResponse(c.getId(),c.getName(),c.getDescription(),c.getParent()==null?null:c.getParent().getId(),c.isActive());}
//   private ProductResponse toProduct(Product p){return new ProductResponse(p.getId(),p.getName(),p.getSku(),p.getDescription(),p.getCategory().getId(),p.getCategory().getName(),p.getUnit().getId(),p.getUnit().getName(),p.getStatus(),p.getWeight(),p.getVolume());}
// }








package com.distribumind.modules.catalog.application.service;

import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;

import com.distribumind.modules.catalog.domain.model.*;
import com.distribumind.modules.catalog.infrastructure.persistence.repository.*;
import com.distribumind.modules.catalog.presentation.dto.CatalogRequests.*;
import com.distribumind.modules.catalog.presentation.dto.CatalogResponses.*;

import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@Transactional
public class CatalogService {

    private final UnitRepository units;
    private final CategoryRepository categories;
    private final ProductRepository products;

    public CatalogService(
            UnitRepository units,
            CategoryRepository categories,
            ProductRepository products
    ) {
        this.units = units;
        this.categories = categories;
        this.products = products;
    }

    // =========================
    // UNITS
    // =========================

    public UnitResponse createUnit(UnitRequest request) {

        String code = normalizeCode(request.code());

        if (units.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Unit code already exists");
        }

        Unit unit = new Unit(
                code,
                request.name().trim(),
                request.allowsDecimal()
        );

        return toUnit(units.save(unit));
    }

    @Transactional(readOnly = true)
    public List<UnitResponse> getUnits() {

        return units.findAll(Sort.by("name"))
                .stream()
                .map(this::toUnit)
                .toList();
    }

    // =========================
    // CATEGORIES
    // =========================

    public CategoryResponse createCategory(CategoryRequest request) {

        String name = normalizeName(request.name());

        Category parent = resolveParent(request.parentId());

        ensureCategoryNameAvailable(name, parent, null);

        Category category = new Category(
                name,
                normalizeDescription(request.description()),
                parent
        );

        return toCategory(categories.save(category));
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> getCategories() {

        return categories.findAll(Sort.by("name"))
                .stream()
                .map(this::toCategory)
                .toList();
    }

    public CategoryResponse updateCategory(
            UUID id,
            CategoryRequest request
    ) {

        Category category = categories.findById(id)
                .orElseThrow(() ->
                        new NotFoundException("Category not found")
                );

        String name = normalizeName(request.name());

        Category parent = resolveParent(request.parentId());

        validateParentHierarchy(category, parent);

        ensureCategoryNameAvailable(name, parent, id);

        category.update(
                name,
                normalizeDescription(request.description()),
                parent
        );

        return toCategory(category);
    }

    public CategoryResponse setCategoryStatus(
            UUID id,
            boolean active
    ) {

        Category category = categories.findById(id)
                .orElseThrow(() ->
                        new NotFoundException("Category not found")
                );

        if (category.isActive() == active) {
            return toCategory(category);
        }

        if (active) {

            Category parent = category.getParent();

            if (parent != null && !parent.isActive()) {
                throw new ConflictException(
                        "Cannot activate a category under an inactive parent"
                );
            }

        } else {

            if (categories.existsByParent_IdAndActiveTrue(id)) {
                throw new ConflictException(
                        "Cannot deactivate a category with active child categories"
                );
            }

            if (products.existsByCategory_IdAndStatus(id, "ACTIVE")) {
                throw new ConflictException(
                        "Cannot deactivate a category containing active products"
                );
            }
        }

        category.setActive(active);

        return toCategory(category);
    }

    // =========================
    // PRODUCTS
    // =========================

    public ProductResponse createProduct(ProductRequest request) {

        String sku = normalizeCode(request.sku());

        if (products.existsBySkuIgnoreCase(sku)) {
            throw new ConflictException("SKU already exists");
        }

        Category category = resolveCategory(request.categoryId());

        Unit unit = resolveUnit(request.unitId());

        Product product = new Product(
                normalizeName(request.name()),
                sku,
                normalizeDescription(request.description()),
                category,
                unit,
                request.weight(),
                request.volume()
        );
        product.verifyDispatchDimensions(Boolean.TRUE.equals(request.dispatchDimensionsVerified()));

        return toProduct(products.save(product));
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> getProducts(
            String query,
            Pageable pageable
    ) {
        return getProducts(query, false, pageable);
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> getProducts(String query, boolean activeOnly, Pageable pageable) {
        if (activeOnly) return products.findActiveProducts(query == null ? "" : query.trim(), pageable).map(this::toProduct);

        String normalizedQuery =
                query == null ? null : query.trim();

        Page<Product> result;

        if (normalizedQuery == null || normalizedQuery.isBlank()) {

            result = products.findAll(pageable);

        } else {

            result = products.findByNameContainingIgnoreCaseOrSkuContainingIgnoreCase(
                    normalizedQuery,
                    normalizedQuery,
                    pageable
            );
        }

        return result.map(this::toProduct);
    }

    @Transactional(readOnly = true)
    public ProductResponse getProduct(UUID id) {

        Product product = products.findById(id)
                .orElseThrow(() ->
                        new NotFoundException("Product not found")
                );

        return toProduct(product);
    }

    @Transactional(readOnly = true)
    public void requireOrderQuantity(UUID id, java.math.BigDecimal quantity) {
        Product product = products.findById(id).orElseThrow(() -> new NotFoundException("Product not found"));
        if (!"ACTIVE".equals(product.getStatus())) {
            throw new ConflictException("Inactive products cannot be ordered");
        }
        if (!product.getUnit().isAllowsDecimal() && quantity.stripTrailingZeros().scale() > 0) {
            throw new ConflictException("A whole quantity is required for SKU " + product.getSku());
        }
    }

    public ProductResponse updateProduct(
            UUID id,
            ProductRequest request
    ) {

        Product product = products.findById(id)
                .orElseThrow(() ->
                        new NotFoundException("Product not found")
                );

        String sku = normalizeCode(request.sku());

        if (products.existsBySkuIgnoreCaseAndIdNot(sku, id)) {
            throw new ConflictException("SKU already exists");
        }

        Category category = resolveCategory(request.categoryId());

        Unit unit = resolveUnit(request.unitId());

        product.update(
                normalizeName(request.name()),
                sku,
                normalizeDescription(request.description()),
                category,
                unit,
                request.weight(),
                request.volume()
        );
        product.verifyDispatchDimensions(Boolean.TRUE.equals(request.dispatchDimensionsVerified()));

        return toProduct(product);
    }

    public ProductResponse setProductStatus(
            UUID id,
            String status
    ) {

        Product product = products.findById(id)
                .orElseThrow(() ->
                        new NotFoundException("Product not found")
                );

        if (!"ACTIVE".equals(status) && !"INACTIVE".equals(status)) {
            throw new ConflictException("Invalid product status");
        }

        if ("ACTIVE".equals(status)
                && !product.getCategory().isActive()) {

            throw new ConflictException(
                    "Cannot activate a product under an inactive category"
            );
        }

        product.setStatus(status);

        return toProduct(product);
    }

    // =========================
    // VALIDATION & HELPERS
    // =========================

    private Category resolveCategory(UUID categoryId) {

        Category category = categories.findById(categoryId)
                .orElseThrow(() ->
                        new NotFoundException("Category not found")
                );

        if (!category.isActive()) {
            throw new ConflictException(
                    "Cannot assign an inactive category"
            );
        }

        return category;
    }

    private Unit resolveUnit(UUID unitId) {

        return units.findById(unitId)
                .orElseThrow(() ->
                        new NotFoundException("Unit not found")
                );
    }

    private Category resolveParent(UUID parentId) {

        if (parentId == null) {
            return null;
        }

        Category parent = categories.findById(parentId)
                .orElseThrow(() ->
                        new NotFoundException("Parent category not found")
                );

        if (!parent.isActive()) {
            throw new ConflictException(
                    "Cannot use an inactive parent category"
            );
        }

        return parent;
    }

    private void validateParentHierarchy(
            Category category,
            Category newParent
    ) {

        Category current = newParent;

        while (current != null) {

            if (current.getId().equals(category.getId())) {
                throw new ConflictException(
                        "Circular category hierarchy is not allowed"
                );
            }

            current = current.getParent();
        }
    }

    private void ensureCategoryNameAvailable(
            String name,
            Category parent,
            UUID excludedId
    ) {

        UUID parentId = parent == null ? null : parent.getId();

        boolean exists;

        if (excludedId == null) {

            exists = categories.existsWithNameAndParent(
                    name,
                    parentId
            );

        } else {

            exists = categories.existsWithNameAndParentExcludingId(
                    name,
                    parentId,
                    excludedId
            );
        }

        if (exists) {
            throw new ConflictException(
                    "A category with this name already exists under the same parent"
            );
        }
    }

    private String normalizeCode(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeName(String value) {
        return value.trim();
    }

    private String normalizeDescription(String value) {
        return value == null || value.isBlank()
                ? null
                : value.trim();
    }

    // =========================
    // RESPONSE MAPPERS
    // =========================

    private UnitResponse toUnit(Unit unit) {

        return new UnitResponse(
                unit.getId(),
                unit.getCode(),
                unit.getName(),
                unit.isAllowsDecimal()
        );
    }

    private CategoryResponse toCategory(Category category) {

        return new CategoryResponse(
                category.getId(),
                category.getName(),
                category.getDescription(),
                category.getParent() == null
                        ? null
                        : category.getParent().getId(),
                category.isActive()
        );
    }

    private ProductResponse toProduct(Product product) {

        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getSku(),
                product.getDescription(),
                product.getCategory().getId(),
                product.getCategory().getName(),
                product.getUnit().getId(),
                product.getUnit().getName(),
                product.getStatus(),
                product.getWeight(),
                product.getVolume(),
                product.isDispatchDimensionsVerified()
        );
    }
}
