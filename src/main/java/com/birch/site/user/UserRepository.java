package com.birch.site.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, BigDecimal> {
    @Override
    List<User> findAllById(Iterable<BigDecimal> bigDecimals);
    Optional<User> findByEmail(String email);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByPhoneNumber(String phoneNumber);
    Optional<User> findByMemberNo(String memberNo);

    /** Highest member number in use (12 for "BIR00012"), or 0 when there are none. */
    @Query(value = "select coalesce(max(cast(substring(member_no from 4) as bigint)), 0) from admin.users where member_no ~ '^BIR[0-9]+$'", nativeQuery = true)
    long maxMemberNumber();
}
