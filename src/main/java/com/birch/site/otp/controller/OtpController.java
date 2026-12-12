package com.birch.site.otp.controller;


import com.birch.site.otp.service.OtpService;
import com.birch.site.user.User;
import com.birch.site.user.UserRepository;
import com.birch.site.utills.models.ApiResponseWrapper;
import com.birch.site.utills.services.UtilsService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class OtpController {

    private final UserRepository userRepository;
    private final OtpService otpService;
    private final UtilsService utilsService;

    @PostMapping("/Check-otp-required")
    public ApiResponseWrapper<String> checkOtpRequired(HttpServletRequest request, HttpServletResponse httpServletResponse) {
        String isOtpEnabled= "TRUE";
        return ApiResponseWrapper.success(isOtpEnabled,null);
    }

    @PostMapping("/send-otp")
    public ApiResponseWrapper<String> sendOtp(@RequestParam String username,@RequestParam String channel) {
        User user = userRepository.findByEmail(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        otpService.sendOrResendOtp(user,channel);
        return ApiResponseWrapper.success("OTP sent successfully",null);
    }

    @PostMapping("/resend-otp")
    public ApiResponseWrapper<String> resendOtp(@RequestParam String username, @RequestParam String channel) {
        User user = userRepository.findByEmail(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        otpService.sendOrResendOtp(user,channel);
        return ApiResponseWrapper.success("OTP resent successfully",null);
    }

    @PostMapping("/verify-otp")
    public ApiResponseWrapper<String> verifyOtp(@RequestParam String username,
                                            @RequestParam String otp) {
        User user = userRepository.findByEmail(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        if (otpService.validateOtp(user, otp)) {
            return ApiResponseWrapper.success("OTP verified, login successful");
        }
        return ApiResponseWrapper.error(" Invalid or expired OTP Status: "+HttpStatus.UNAUTHORIZED ,null);
    }
}
