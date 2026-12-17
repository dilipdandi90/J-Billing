package com.jbilling.repository;

import com.jbilling.entity.StockItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StockItemRepository extends JpaRepository<StockItem, Long> {
    List<StockItem> findByUserIdOrderByMetalAscNameAsc(Long userId);

    Optional<StockItem> findByIdAndUserId(Long id, Long userId);

    List<StockItem> findByPiecesGreaterThan(int pieces);
}
