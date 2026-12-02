package com.jbilling.repository;

import com.jbilling.entity.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    Optional<Invoice> findByIdAndUserId(Long id, Long userId);

    Optional<Invoice> findByShareToken(String shareToken);

    boolean existsByUserIdAndInvoiceNumber(Long userId, String invoiceNumber);

    List<Invoice> findByUserIdAndCustomerIdOrderByInvoiceDateDescIdDesc(Long userId, Long customerId);

    List<Invoice> findTop8ByUserIdOrderByIdDesc(Long userId);

    long countByUserId(Long userId);

    @Query("""
            select i from Invoice i
            where i.user.id = :userId
              and (:q is null or :q = ''
                   or lower(i.invoiceNumber) like lower(concat('%', :q, '%'))
                   or lower(i.customerName) like lower(concat('%', :q, '%'))
                   or i.customerMobile like concat('%', :q, '%'))
              and (:status is null or :status = '' or i.status = :status)
              and (:from is null or i.invoiceDate >= :from)
              and (:to is null or i.invoiceDate <= :to)
            order by i.invoiceDate desc, i.id desc
            """)
    List<Invoice> search(@Param("userId") Long userId,
                         @Param("q") String q,
                         @Param("status") String status,
                         @Param("from") LocalDate from,
                         @Param("to") LocalDate to);

    @Query("""
            select i from Invoice i
            where i.user.id = :userId and i.invoiceDate between :from and :to
            """)
    List<Invoice> findInRange(@Param("userId") Long userId,
                              @Param("from") LocalDate from,
                              @Param("to") LocalDate to);

    @Query("select coalesce(sum(i.balanceDue), 0) from Invoice i where i.user.id = :userId")
    BigDecimal totalOutstanding(@Param("userId") Long userId);
}
