package com.jbilling.repository;

import com.jbilling.entity.StockUnit;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StockUnitRepository extends JpaRepository<StockUnit, Long> {

    List<StockUnit> findByStockItemIdOrderByIdAsc(Long stockItemId);

    List<StockUnit> findByStockItemIdAndStatusOrderByIdAsc(Long stockItemId, String status);

    Optional<StockUnit> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserIdAndSerialNumberIgnoreCase(Long userId, String serialNumber);

    long countByStockItemId(Long stockItemId);

    long countByStockItemIdAndStatus(Long stockItemId, String status);

    @Query("select coalesce(max(u.serialSeq), 0) from StockUnit u where u.user.id = :userId and upper(u.serialPrefix) = upper(:prefix)")
    Long findMaxSeq(@Param("userId") Long userId, @Param("prefix") String prefix);

    @Query("""
            select u from StockUnit u
            join fetch u.stockItem s
            where u.user.id = :userId
              and (:status = '' or u.status = :status)
              and (:q = ''
                   or lower(u.serialNumber) like lower(concat('%', :q, '%'))
                   or lower(coalesce(u.huid, '')) like lower(concat('%', :q, '%'))
                   or lower(s.name) like lower(concat('%', :q, '%'))
                   or lower(coalesce(s.purity, '')) like lower(concat('%', :q, '%')))
            order by u.id asc
            """)
    List<StockUnit> searchUnits(@Param("userId") Long userId,
                                @Param("status") String status,
                                @Param("q") String q,
                                Pageable pageable);

    @Modifying
    @Query("delete from StockUnit u where u.stockItem.id = :id")
    void deleteByStockItemId(@Param("id") Long id);
}
