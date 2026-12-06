package com.distribumind.modules.pricing.application.service;

import static com.distribumind.modules.pricing.presentation.dto.PriceListDtos.*;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.catalog.application.service.CatalogService;
import com.distribumind.modules.customers.application.service.CustomerService;
import com.distribumind.modules.pricing.infrastructure.persistence.PriceListRepository;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class PricingService {
    private final PriceListRepository lists;
    private final CatalogService catalog;
    private final CustomerService customers;
    private final AuditService audit;
    private final CurrentUserFacade user;

    public PricingService(PriceListRepository lists, CatalogService catalog, CustomerService customers,
                          AuditService audit, CurrentUserFacade user) {
        this.lists = lists;
        this.catalog = catalog;
        this.customers = customers;
        this.audit = audit;
        this.user = user;
    }

    public List<PriceList> list(boolean scoped, UUID customerId) {
        requireCustomerScope(scoped, customerId);
        return lists.list(scoped, customerId);
    }

    public PriceListDetail detail(UUID id, boolean scoped) {
        PriceList list = find(id);
        requireCustomerScope(scoped, list.customerId());
        return new PriceListDetail(list, lists.items(id));
    }

    @Transactional
    public PriceListDetail save(UUID id, ListRequest request) {
        lists.lockWrites();
        boolean creating = id == null;
        UUID listId = creating ? UUID.randomUUID() : id;
        PriceList existing = creating ? null : find(listId);
        if (request.validFrom() != null && request.validTo() != null && request.validFrom().isAfter(request.validTo())) {
            throw new ConflictException("End date must be on or after the start date");
        }
        if (request.customerId() != null && !customers.get(request.customerId()).active() && request.active()) {
            throw new ConflictException("An active price list requires an active customer");
        }
        if (creating) lists.create(listId, request);
        else lists.update(listId, request);
        if (request.items() != null) saveItems(listId, request.items(), existing);
        validateOverlap(listId);
        record(listId, creating ? "PRICE_LIST_CREATED" : "PRICE_LIST_UPDATED");
        return detail(listId, false);
    }

    @Transactional
    public PriceListDetail addTier(UUID id, TierRequest tier) {
        lists.lockWrites();
        find(id);
        requireActiveProduct(tier.productId());
        if (lists.items(id).stream().anyMatch(existing -> sameTier(existing, tier))) {
            throw new ConflictException("A product cannot have two tiers with the same minimum quantity");
        }
        lists.addItem(id, tier);
        validateOverlap(id);
        record(id, "PRICE_TIER_ADDED");
        return detail(id, false);
    }

    public Quote quote(UUID customerId, UUID productId, BigDecimal quantity, LocalDate date, boolean scoped) {
        requireCustomerScope(scoped, customerId);
        if (customerId != null && !customers.get(customerId).active()) {
            throw new ConflictException("Cannot quote for an inactive customer");
        }
        requireActiveProduct(productId);
        List<Quote> quotes = lists.quotes(customerId, productId, quantity, date);
        boolean customerPriceExists = quotes.stream().anyMatch(Quote::customerSpecific);
        List<Quote> preferred = quotes.stream().filter(quote -> quote.customerSpecific() == customerPriceExists).toList();
        if (preferred.isEmpty()) throw new NotFoundException("No price matches this product, quantity and date");
        if (preferred.size() > 1) throw new ConflictException("Multiple same-priority price lists match this quote");
        return preferred.get(0);
    }

    private PriceList find(UUID id) {
        return lists.find(id).orElseThrow(() -> new NotFoundException("Price list not found"));
    }

    private void requireCustomerScope(boolean scoped, UUID customerId) {
        if (scoped && customerId != null
                && !user.currentUserId().orElseThrow().equals(customers.get(customerId).salesRepId())) {
            throw new NotFoundException("Customer not found");
        }
    }

    private void saveItems(UUID id, List<TierRequest> tiers, PriceList existing) {
        record TierKey(UUID productId, BigDecimal quantity) {}
        var distinct = new HashSet<TierKey>();
        var previous = existing == null ? List.<TierRequest>of() : lists.items(id);
        for (TierRequest tier : tiers) {
            boolean unchanged = previous.stream().anyMatch(old ->
                    sameTier(old, tier) && old.unitPrice().compareTo(tier.unitPrice()) == 0);
            if (!unchanged) requireActiveProduct(tier.productId());
            if (!distinct.add(new TierKey(tier.productId(), tier.minQty().stripTrailingZeros()))) {
                throw new ConflictException("A product cannot have two tiers with the same minimum quantity");
            }
        }
        lists.replaceItems(id, tiers);
    }

    private boolean sameTier(TierRequest first, TierRequest second) {
        return first.productId().equals(second.productId()) && first.minQty().compareTo(second.minQty()) == 0;
    }

    private void requireActiveProduct(UUID id) {
        if (!"ACTIVE".equals(catalog.getProduct(id).status())) {
            throw new ConflictException("Cannot price an inactive product");
        }
    }

    private void validateOverlap(UUID id) {
        if (lists.hasOverlap(id)) {
            throw new ConflictException("An active price list at the same priority already covers this product and date range");
        }
    }

    private void record(UUID id, String action) {
        audit.record(user.currentUserId().orElse(null), action, "PRICE_LIST", id.toString(), "Price list changed");
    }
}
