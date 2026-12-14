package com.birch.site.loan;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

public interface LoanRepository extends JpaRepository<Loan, Long> {

    List<Loan> findAllByOrderByCreatedAtDesc();

    List<Loan> findByApplicantIdOrderByCreatedAtDesc(Long applicantId);

    @Query("select distinct l from Loan l left join l.guarantors g "
            + "where l.applicantId = :userId or g.userId = :userId order by l.createdAt desc")
    List<Loan> findVisibleTo(@Param("userId") Long userId);

    long countByStatusIn(Collection<LoanStatus> statuses);

    long countByStatus(LoanStatus status);

    @Query("select coalesce(sum(l.amount), 0) from Loan l where l.status = :status")
    BigDecimal sumAmountByStatus(@Param("status") LoanStatus status);

    /** Total amount each member stands behind: half of every active loan they guarantee and have not declined. */
    @Query("select g.userId, coalesce(sum(l.amount), 0) / 2 from Loan l join l.guarantors g "
            + "where l.status in :statuses and g.status <> com.birch.site.loan.GuarantorStatus.DECLINED group by g.userId")
    List<Object[]> guaranteedByUser(@Param("statuses") Collection<LoanStatus> statuses);
}
