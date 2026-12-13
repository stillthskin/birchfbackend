package com.birch.site.user;

import com.birch.site.user.dtos.CreateUserRequest;
import com.birch.site.user.dtos.UserResponse;
import com.birch.site.utills.models.ApiResponseWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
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
            description = "Create a user (logged-in callers only). A temporary password is generated and emailed; the user must change it on first login.")
    @PostMapping
    public ResponseEntity<ApiResponseWrapper<UserResponse>> addUser(@RequestBody CreateUserRequest request) {
        User user = userService.createUserWithDefaultPassword(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponseWrapper.success("User created. Temporary password sent to " + user.getEmail(),
                        UserResponse.from(user)));
    }
}
