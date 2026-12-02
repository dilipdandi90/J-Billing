package com.jbilling.repository;

import com.jbilling.entity.Customer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    Optional<Customer> findByIdAndUserId(Long id, Long userId);

    Optional<Customer> findFirstByUserIdAndMobile(Long userId, String mobile);

    long countByUserId(Long userId);

    @Query("""
            select c from Customer c
            where c.user.id = :userId
              and (:q is null or :q = ''
                   or lower(c.name) like lower(concat('%', :q, '%'))
                   or c.mobile like concat('%', :q, '%'))
            order by c.name asc
            """)
    List<Customer> search(@Param("userId") Long userId, @Param("q") String q);
}
