package com.birch.site.auth.controller;




import com.birch.site.auth.model.dtos.request.AuthenticationRequest;
import com.birch.site.auth.model.dtos.request.PasswordResetRequest;
import com.birch.site.auth.model.dtos.response.AuthenticationResponse;
import com.birch.site.auth.service.AuthenticationService;
import com.birch.site.otp.service.OtpService;
import com.birch.site.user.User;
import com.birch.site.user.UserRepository;
import com.birch.site.user.UserService;
import com.birch.site.user.dtos.CreateUserRequest;
import com.birch.site.user.dtos.UserResponse;
import com.birch.site.utills.models.ApiResponseWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Authentication", description = "APIs for user authentication and token management")
public class AuthController {

    private final AuthenticationService authenticationService;
    private final UserRepository userRepository;
    private final OtpService otpService;
    private final UserService userService;

    @Operation(summary = "User login", description = "Authenticate user with email and password and return a JWT token")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Login successful, JWT returned",content = @Content(schema = @Schema(implementation = AuthenticationResponse.class))),
            @ApiResponse(responseCode = "401", description = "Invalid credentials", content = @Content)
    })
    @PostMapping("/login")
    public ResponseEntity<ApiResponseWrapper<AuthenticationResponse>> login(@RequestBody AuthenticationRequest authenticationRequest) throws IOException {
        //log.info("Login Request--->: {}", authenticationRequest);
        var response = authenticationService.authenticate(authenticationRequest);

        if (response.isSuccess()) {
            return ResponseEntity.ok(ApiResponseWrapper.success(response));

        }else {
            return ResponseEntity.ok(ApiResponseWrapper.error("Invalid credentials"));

        }

    }

    @Operation(summary = "Register user",
            description = "Self-registration. A temporary password is generated and emailed; the user must change it on first login.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "User registered, temporary password emailed", content = @Content(schema = @Schema(implementation = UserResponse.class))),
            @ApiResponse(responseCode = "400", description = "Missing fields or user already exists", content = @Content)
    })
    @PostMapping("/register")
    public ResponseEntity<ApiResponseWrapper<UserResponse>> register(@RequestBody CreateUserRequest request) {
        User user = userService.createUserWithDefaultPassword(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponseWrapper.success("Registration successful. Check your email for your temporary password.",
                        UserResponse.from(user)));
    }

    @Operation(summary = "Refresh token", description = "Generate a new access token using a valid refresh token")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Token refreshed successfully",content = @Content(schema = @Schema(implementation = AuthenticationResponse.class))),
            @ApiResponse(responseCode = "401", description = "Invalid or expired refresh token", content = @Content)
    })
    @PostMapping("/refresh-token")
    public ResponseEntity<ApiResponseWrapper<AuthenticationResponse>> refreshToken(HttpServletRequest request) throws IOException {
        return ResponseEntity.ok(ApiResponseWrapper.success(authenticationService.refreshToken(request)));
    }

    @Operation(summary = "User logout", description = "Revoke all active tokens for the given user ID")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Logout successful, tokens revoked", content = @Content(schema = @Schema(implementation = Boolean.class))),
            @ApiResponse(responseCode = "404", description = "User not found", content = @Content)
    })
    @PostMapping("/logout/{id}")
    public ResponseEntity<ApiResponseWrapper<Boolean>> logout(@PathVariable Long id) throws IOException {
        return ResponseEntity.ok(ApiResponseWrapper.success(authenticationService.revokeAllUserTokens(id)));
    }


    @Operation(summary = "Reset password", description = "Reset a user’s password using a valid reset token")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Password reset successfully", content = @Content(schema = @Schema(implementation = String.class))),
            @ApiResponse(responseCode = "401", description = "Invalid or expired token", content = @Content)
    })
    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponseWrapper<String>> resetFirstTimePassword(@RequestBody @Valid PasswordResetRequest passwordResetRequest, HttpServletRequest request, HttpServletResponse response) throws IOException {

        var success = authenticationService.resetFirstTimePassword(request, passwordResetRequest.getNewPassword());

        if (success) {
            return ResponseEntity.ok(ApiResponseWrapper.success("Password reset successfully!"));
        } else {
            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponseWrapper.error("Invalid or expired token"));
        }
    }


    @PostMapping("/request-otp")
    public ApiResponseWrapper<String> sendOtp(@RequestParam(required = true) String username,@RequestParam String channel) {
        User user = userRepository.findByEmail(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        otpService.sendOrResendResetPasswordOtp(user,channel);
        return ApiResponseWrapper.success("OTP sent successfully",null);
    }


    @PostMapping("/change-password")
    public ApiResponseWrapper<String> changePassword(@RequestParam(required = true) String email,@RequestParam(required = true) String newPassword) throws IOException {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        var changed = authenticationService.normalPasswordReset(user.getEmail(), newPassword);
        if (changed) {
            return ApiResponseWrapper.success("Password reset successfully",null);
        }else {
            return ApiResponseWrapper.error("Failed to change password",null);
        }
    }


}
