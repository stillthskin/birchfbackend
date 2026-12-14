package com.birch.site.contribution;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

public interface ContributionRepository extends JpaRepository<Contribution, Long> {

    List<Contribution> findByUserIdOrderByDateDesc(Long userId);

    List<Contribution> findTop50ByOrderByIdDesc();

    boolean existsByRefIgnoreCase(String ref);

    boolean existsByBankRefIgnoreCase(String bankRef);

    /** True if this reference is already used, as an M-Pesa code or as a bank reference. */
    default boolean referenceUsed(String ref) {
        return ref != null && !ref.isBlank() && (existsByRefIgnoreCase(ref.trim()) || existsByBankRefIgnoreCase(ref.trim()));
    }

    List<Contribution> findByUserIdAndPeriodBetweenOrderByDateAscIdAsc(Long userId, String fromPeriod, String toPeriod);

    boolean existsByUserIdAndPeriodAndType(Long userId, String period, ContributionType type);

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
