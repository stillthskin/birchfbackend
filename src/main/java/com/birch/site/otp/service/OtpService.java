package com.birch.site.otp.service;



import com.birch.site.config.rabbitmq.RabbitMqPublisher;
import com.birch.site.otp.model.dtos.response.OtpDto;
import com.birch.site.otp.model.entity.Otp;
import com.birch.site.otp.repository.OtpRepository;
import com.birch.site.user.User;
import com.birch.site.utills.services.EmailService;
import com.birch.site.utills.services.UtilsService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class OtpService {

    private final OtpRepository otpRepository;
    private final UtilsService otpUtil;
    private final EmailService emailService;
    private final RabbitMqPublisher rabbitMqPublisher;
    //private final SmsService smsService;

    @Transactional
    public void sendOrResendOtp(User user, String channel) {
        // Remove old OTP if exists
        otpRepository.deleteByUser(user);

        String otp = otpUtil.generateOtp();

        Otp otpEntity = new Otp();
        otpEntity.setUser(user);
        otpEntity.setOtp(otp);
        otpEntity.setExpiry(LocalDateTime.now().plusMinutes(5));
        otpRepository.save(otpEntity);

        // Create payload
        if (user.getEmail() != null && Objects.equals(channel, "email")) {
            OtpDto emailEvent = new OtpDto(
                    user.getUsrId(),
                    user.getEmail(),
                    null,
                    user.getFirstname(),
                    otp,
                    "EMAIL"
            );
            rabbitMqPublisher.publishToOutQueue(emailEvent, "otp_email_queue");


        }

        if (user.getPhoneNumber() != null&& Objects.equals(channel, "sms")) {
            OtpDto smsEvent = new OtpDto(
                    user.getUsrId(),
                    null,
                    user.getPhoneNumber(),
                    user.getFirstname(),
                    otp,
                    "SMS"
            );
            rabbitMqPublisher.publishToOutQueue(smsEvent, "otp_sms_queue");
        }
    }


    @Transactional
    public void sendOrResendResetPasswordOtp(User user, String channel) {
        // Remove old OTP if exists
        otpRepository.deleteByUser(user);

        String otp = otpUtil.generateOtp();

        Otp otpEntity = new Otp();
        otpEntity.setUser(user);
        otpEntity.setOtp(otp);
        otpEntity.setExpiry(LocalDateTime.now().plusMinutes(5));
        otpRepository.save(otpEntity);

        // Create payload
        if (user.getEmail() != null && Objects.equals(channel, "email")) {
            OtpDto emailEvent = new OtpDto(
                    user.getUsrId(),
                    user.getEmail(),
                    null,
                    user.getFirstname(),
                    otp,
                    "EMAIL"
            );
            rabbitMqPublisher.publishToOutQueue(emailEvent, "reset_otp_email_queue");


        }

        if (user.getPhoneNumber() != null&& Objects.equals(channel, "sms")) {
            OtpDto smsEvent = new OtpDto(
                    user.getUsrId(),
                    null,
                    user.getPhoneNumber(),
                    user.getFirstname(),
                    otp,
                    "SMS"
            );
            rabbitMqPublisher.publishToOutQueue(smsEvent, "otp_sms_queue");
        }
    }

    public boolean validateOtp(User user, String otp) {
        return otpRepository.findTopByUserOrderByExpiryDesc(user)
                .filter(o -> !o.isExpired() && o.getOtp().equals(otp))
                .isPresent();
    }
}
