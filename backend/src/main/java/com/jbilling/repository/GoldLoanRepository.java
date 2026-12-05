package com.jbilling.repository;

import com.jbilling.entity.GoldLoan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GoldLoanRepository extends JpaRepository<GoldLoan, Long> {
    List<GoldLoan> findByUserIdOrderByIdDesc(Long userId);

    List<GoldLoan> findByUserIdAndStatusOrderByDueDateAsc(Long userId, String status);

    Optional<GoldLoan> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserIdAndLoanNumber(Long userId, String loanNumber);
}
