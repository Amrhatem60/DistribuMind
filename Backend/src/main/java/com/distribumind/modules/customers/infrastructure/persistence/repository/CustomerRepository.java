package com.distribumind.modules.customers.infrastructure.persistence.repository;

import com.distribumind.modules.customers.domain.model.Customer;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {
    boolean existsByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCaseAndIdNot(String code, UUID id);
    Optional<Customer> findByIdAndSalesRepId(UUID id, UUID salesRepId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select customer from Customer customer where customer.id = :id")
    Optional<Customer> findForUpdate(@Param("id") UUID id);

    @Query("select customer.id from Customer customer where customer.salesRepId = :salesRepId")
    java.util.List<UUID> assignedCustomerIds(@Param("salesRepId") UUID salesRepId);

    @Query("""
            select customer
            from Customer customer
            where (:scoped = false or customer.salesRepId = :salesRepId)
              and (:activeOnly = false or customer.active = true)
              and (
                  coalesce(:query, '') = ''
                  or lower(customer.name) like lower(concat('%', :query, '%'))
                  or lower(customer.code) like lower(concat('%', :query, '%'))
              )
            """)
    Page<Customer> findVisible(
            @Param("salesRepId") UUID salesRepId,
            @Param("query") String query,
            @Param("scoped") boolean scoped,
            @Param("activeOnly") boolean activeOnly,
            Pageable pageable
    );

    Page<Customer> findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(
            String name, String code, Pageable pageable);
}
