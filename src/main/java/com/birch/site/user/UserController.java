package com.birch.site.user;

import com.birch.site.user.dtos.CreateUserRequest;
import com.birch.site.user.dtos.UpdateUserRequest;
import com.birch.site.user.dtos.UserResponse;
import com.birch.site.utills.models.ApiResponseWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
@Tag(name = "Users", description = "User management (requires a valid JWT)")
public class UserController {

    private final UserService userService;

    @Operation(summary = "Add user",
            description = "Create a user. ADMIN and SUPER_ADMIN only; ADMIN may assign USER, APPROVER_1 or APPROVER_2, SUPER_ADMIN any role. A temporary password is generated and emailed; the user must change it on first login.")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @PostMapping
    public ResponseEntity<ApiResponseWrapper<UserResponse>> addUser(@RequestBody CreateUserRequest request,
                                                                    @AuthenticationPrincipal User creator) {
        User user = userService.addUser(request, creator);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponseWrapper.success("User created. Temporary password sent to " + user.getEmail(),
                        UserResponse.from(user)));
    }

    @Operation(summary = "Update user",
            description = "Update a user's details and/or role. ADMIN and SUPER_ADMIN only. Only the fields sent are changed. ADMIN may edit and assign USER, APPROVER_1 or APPROVER_2; SUPER_ADMIN any role. Nobody can change their own role. A role change takes effect on the user's next request; the role claim in their JWT updates when they next log in or refresh.")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @PutMapping("/{userId}")
    public ResponseEntity<ApiResponseWrapper<UserResponse>> updateUser(@PathVariable Long userId,
                                                                       @RequestBody UpdateUserRequest request,
                                                                       @AuthenticationPrincipal User editor) {
        User user = userService.updateUser(userId, request, editor);
        return ResponseEntity.ok(ApiResponseWrapper.success("User updated", UserResponse.from(user)));
    }
}
