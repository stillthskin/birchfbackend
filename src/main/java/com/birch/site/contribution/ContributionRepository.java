package com.birch.site.contribution;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

public interface ContributionRepository extends JpaRepository<Contribution, Long> {

    List<Contribution> findByUserIdOrderByDateDesc(Long userId);

    @Query("select coalesce(sum(c.amount), 0) from Contribution c where c.userId = :userId")
    BigDecimal savingsOf(@Param("userId") Long userId);

    @Query("select c.userId, coalesce(sum(c.amount), 0) from Contribution c group by c.userId")
    List<Object[]> savingsByUser();

    @Query("select coalesce(sum(c.amount), 0) from Contribution c")
    BigDecimal total();

    @Query("select coalesce(sum(c.amount), 0) from Contribution c where c.type = :type")
    BigDecimal totalByType(@Param("type") ContributionType type);

    @Query("select c.period, c.type, coalesce(sum(c.amount), 0) from Contribution c where c.period in :periods group by c.period, c.type")
    List<Object[]> totalsByPeriodAndType(@Param("periods") Collection<String> periods);
}
