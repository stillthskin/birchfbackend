package com.birch.site.otp.repository;



import com.birch.site.otp.model.entity.Otp;
import com.birch.site.user.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OtpRepository extends JpaRepository<Otp, Long> {

    Optional<Otp> findTopByUserOrderByExpiryDesc(User user);

    void deleteByUser(User user);
}
