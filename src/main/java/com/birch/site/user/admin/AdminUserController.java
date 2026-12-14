package com.birch.site.user.admin;

import com.birch.site.contribution.ContributionRepository;
import com.birch.site.user.Role;
import com.birch.site.user.User;
import com.birch.site.user.UserRepository;
import com.birch.site.user.UserStatus;
import com.birch.site.utills.models.ApiResponseWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.*;

/**
 * Member admin screen. Roles and statuses use the backend names (USER, APPROVER_1, ..., ACTIVE, DISABLED, LOCKED);
 * the front end translates them in src/api/index.js.
 */
@RestController
@RequestMapping("/admin/users")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Admin users", description = "List users and change role or status. ADMIN and SUPER_ADMIN only.")
public class AdminUserController {

    private final UserRepository users;
    private final ContributionRepository contributions;

    @Operation(summary = "List users", description = "Every user. SUPER_ADMIN also gets each user's savings.")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @GetMapping
    public ResponseEntity<ApiResponseWrapper<List<Map<String, Object>>>> list(@AuthenticationPrincipal User me) {
        boolean sup = me.getRole() == Role.SUPER_ADMIN;
        Map<Long, BigDecimal> savings = new HashMap<>();
        if (sup) contributions.savingsByUser().forEach(r -> savings.put(((Number) r[0]).longValue(), new BigDecimal(r[1].toString())));
        return ResponseEntity.ok(ApiResponseWrapper.success(users.findAll().stream()
                .sorted(Comparator.comparing(User::getUsrId))
                .map(u -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", u.getUsrId());
                    m.put("memberNo", u.getMemberNo());
                    m.put("name", (u.getFirstname() + " " + u.getLastname()).trim());
                    m.put("email", u.getEmail());
                    m.put("phone", u.getPhoneNumber());
                    m.put("role", u.getRole() == null ? Role.USER.name() : u.getRole().name());
                    m.put("status", u.getUsrStatus() == null ? UserStatus.ACTIVE.name() : u.getUsrStatus().name());
                    if (sup) m.put("savings", savings.getOrDefault(u.getUsrId(), BigDecimal.ZERO));
                    return m;
                }).toList()));
    }

    /**
     * Body: { role?, status? }. Nobody changes their own account.
     * The editor must be allowed to assign the user's current role and the new one (see Role.assignableRoles),
     * so an ADMIN can only manage USER, APPROVER_1 and APPROVER_2 accounts.
     */
    @Operation(summary = "Change role or status")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @PatchMapping("/{id}")
    @Transactional
    public ResponseEntity<ApiResponseWrapper<String>> update(@PathVariable Long id, @RequestBody Map<String, String> patch,
                                                             @AuthenticationPrincipal User me) {
        if (id.equals(me.getUsrId())) throw new IllegalArgumentException("You cannot change your own role or status.");
        User u = users.findById(BigDecimal.valueOf(id)).orElseThrow(() -> new NoSuchElementException("Member not found."));
        if (!me.getRole().canAssign(u.getRole())) throw new AccessDeniedException("You cannot change a user with role " + u.getRole() + ".");
        String role = patch.get("role"), status = patch.get("status");
        if (role != null && !role.isBlank()) {
            Role r = Role.parse(role);
            if (!me.getRole().canAssign(r)) throw new AccessDeniedException("You cannot give the role " + r + ".");
            u.setRole(r);
        }
        if (status != null && !status.isBlank()) {
            UserStatus s;
            try { s = UserStatus.valueOf(status.trim().toUpperCase()); }
            catch (IllegalArgumentException e) { throw new IllegalArgumentException("Status must be ACTIVE, DISABLED or LOCKED."); }
            u.setUsrStatus(s);
            if (s == UserStatus.ACTIVE) u.setNoOfRetries(0);
        }
        users.save(u);
        log.info("User {} updated user {}: {}", me.getUsrId(), id, patch);
        return ResponseEntity.ok(ApiResponseWrapper.success("User updated", null));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiResponseWrapper<String>> notFound(NoSuchElementException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponseWrapper.error(ex.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponseWrapper<String>> denied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiResponseWrapper.error(ex.getMessage()));
    }
}
