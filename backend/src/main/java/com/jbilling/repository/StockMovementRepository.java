package com.jbilling.repository;

import com.jbilling.entity.StockMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {
    List<StockMovement> findTop100ByStockItemIdOrderByIdDesc(Long stockItemId);

    @Modifying
    @Query("delete from StockMovement m where m.stockItem.id = :id")
    void deleteByStockItemId(@Param("id") Long id);
}
