package com.birch.site.statement.estatement;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface IssuedStatementRepository extends JpaRepository<IssuedStatement, Long> {
    Optional<IssuedStatement> findByCode(String code);

    boolean existsByCode(String code);
}
