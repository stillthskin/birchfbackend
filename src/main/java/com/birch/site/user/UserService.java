package com.birch.site.user;

import com.birch.site.config.rabbitmq.RabbitMqPublisher;
import com.birch.site.user.dtos.CreateUserRequest;
import com.birch.site.user.dtos.RegisterRequest;
import com.birch.site.user.dtos.UpdateUserRequest;
import com.birch.site.utills.models.WelcomeEmailTemplateDto;
import com.birch.site.utills.services.UtilsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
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

    /** Self-registration: always creates a USER; the request carries no role. */
    @Transactional
    public User register(RegisterRequest request) {
        return createUserWithDefaultPassword(CreateUserRequest.builder()
                .firstname(request.getFirstname())
                .lastname(request.getLastname())
                .email(request.getEmail())
                .phoneNumber(request.getPhoneNumber())
                .username(request.getUsername())
                .build(), Role.USER);
    }

    /**
     * Add user by a logged-in admin. SUPER_ADMIN may assign any role;
     * ADMIN may assign USER, APPROVER_1 and APPROVER_2.
     */
    @Transactional
    public User addUser(CreateUserRequest request, User creator) {
        Role role = Role.parse(request.getRole());
        if (creator.getRole() == null || !creator.getRole().canAssign(role)) {
            throw new AccessDeniedException("You are not allowed to create users with role " + role);
        }
        return createUserWithDefaultPassword(request, role);
    }

    /**
     * Update user by a logged-in admin. Only the fields sent are changed.
     * The editor must be allowed to assign both the user's current role and any new role,
     * so an ADMIN cannot edit an ADMIN or SUPER_ADMIN, nor promote anyone to those roles.
     * Nobody can change their own role.
     */
    @Transactional
    public User updateUser(Long userId, UpdateUserRequest request, User editor) {
        User user = findById(BigDecimal.valueOf(userId));
        Role editorRole = editor.getRole();
        if (editorRole == null || !editorRole.canAssign(user.getRole())) {
            throw new AccessDeniedException("You are not allowed to edit users with role " + user.getRole());
        }

        if (!isBlank(request.getRole())) {
            Role newRole = Role.parse(request.getRole());
            if (newRole != user.getRole()) {
                if (user.getUsrId().equals(editor.getUsrId())) {
                    throw new AccessDeniedException("You cannot change your own role");
                }
                if (!editorRole.canAssign(newRole)) {
                    throw new AccessDeniedException("You are not allowed to assign role " + newRole);
                }
                log.info("User {} changed role of user {} from {} to {}", editor.getUsrId(), user.getUsrId(), user.getRole(), newRole);
                user.setRole(newRole);
            }
        }
        if (!isBlank(request.getFirstname())) {
            user.setFirstname(request.getFirstname().trim());
        }
        if (!isBlank(request.getLastname())) {
            user.setLastname(request.getLastname().trim());
        }
        if (!isBlank(request.getUsername())) {
            String username = request.getUsername().trim();
            if (!username.equalsIgnoreCase(user.getUsername()) && repo.existsByUsernameIgnoreCase(username)) {
                throw new IllegalArgumentException("A user with this username already exists");
            }
            user.setUsername(username);
        }
        if (!isBlank(request.getPhoneNumber())) {
            String phoneNumber = request.getPhoneNumber().trim();
            if (!phoneNumber.equals(user.getPhoneNumber()) && repo.existsByPhoneNumber(phoneNumber)) {
                throw new IllegalArgumentException("A user with this phone number already exists");
            }
            user.setPhoneNumber(phoneNumber);
        }
        return repo.save(user);
    }

    /**
     * Creates a user with a generated temporary password and emails it to them.
     * The user must change the password on first login (firstTimeLogin = true).
     * Callers must run inside a transaction so a failed email publish rolls back the user.
     */
    private User createUserWithDefaultPassword(CreateUserRequest request, Role role) {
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
                .memberNo(role == Role.USER ? MemberNumber.format(repo.maxMemberNumber() + 1) : null)
                .firstname(firstname)
                .lastname(lastname)
                .email(email)
                .username(username)
                .phoneNumber(phoneNumber)
                .role(role)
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

        log.info("Created user {} with role {} and queued welcome email with temporary password", user.getUsrId(), role);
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
