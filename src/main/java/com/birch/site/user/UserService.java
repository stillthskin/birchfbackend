package com.birch.site.user;

import com.birch.site.config.rabbitmq.RabbitMqPublisher;
import com.birch.site.user.dtos.CreateUserRequest;
import com.birch.site.utills.models.WelcomeEmailTemplateDto;
import com.birch.site.utills.services.UtilsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private static final String WELCOME_EMAIL_QUEUE = "welcome_new_user_email_queue";
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final UserRepository repo;
    private final PasswordEncoder passwordEncoder;
    private final UtilsService utilsService;
    private final RabbitMqPublisher rabbitMqPublisher;

    public User findById(BigDecimal userId) {
        return repo.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found: " + userId));
    }

    public User findUserByEmail(String email){
        return repo.findByEmail(email).orElseThrow();
    }

    /**
     * Creates a user with a generated temporary password and emails it to them.
     * Used by both self-registration and admin "add user": they behave identically.
     * The user must change the password on first login (firstTimeLogin = true).
     */
    @Transactional
    public User createUserWithDefaultPassword(CreateUserRequest request) {
        String firstname = required(request.getFirstname(), "First name");
        String lastname = required(request.getLastname(), "Last name");
        String email = required(request.getEmail(), "Email").toLowerCase();
        String phoneNumber = required(request.getPhoneNumber(), "Phone number");
        String username = isBlank(request.getUsername()) ? email : request.getUsername().trim();

        if (!EMAIL_PATTERN.matcher(email).matches()) {
            throw new IllegalArgumentException("Email is not valid");
        }
        if (repo.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("A user with this email already exists");
        }
        if (repo.existsByUsernameIgnoreCase(username)) {
            throw new IllegalArgumentException("A user with this username already exists");
        }
        if (repo.existsByPhoneNumber(phoneNumber)) {
            throw new IllegalArgumentException("A user with this phone number already exists");
        }

        String tempPassword = utilsService.generate10CharPasswordStream();

        User user = repo.save(User.builder()
                .firstname(firstname)
                .lastname(lastname)
                .email(email)
                .username(username)
                .phoneNumber(phoneNumber)
                .password(passwordEncoder.encode(tempPassword))
                .usrStatus(UserStatus.ACTIVE)
                .firstTimeLogin(true)
                .noOfRetries(0)
                .createdDate(LocalDateTime.now())
                .build());

        // Throws if the queue is unreachable, which rolls back the user so they can be re-added.
        rabbitMqPublisher.publishToOutQueue(
                WelcomeEmailTemplateDto.builder()
                        .userId(user.getUsrId())
                        .email(user.getEmail())
                        .firstName(user.getFirstname())
                        .password(tempPassword)
                        .channel("EMAIL")
                        .build(),
                WELCOME_EMAIL_QUEUE);

        log.info("Created user {} and queued welcome email with temporary password", user.getUsrId());
        return user;
    }

    private static String required(String value, String field) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
