package com.birch.site.utills.controllers;


import com.birch.site.user.Role;
import com.birch.site.user.User;
import com.birch.site.user.UserRepository;
import com.birch.site.user.UserStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/setup")
@RequiredArgsConstructor
public class SetUpController implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        createUsers();
    }

    private void createUsers() {
        if (userRepository.findByEmail("tech.dennis.kenda@gmail.com").isEmpty()) {
            User superAdmin = User.builder()
                    .firstname("admin")
                    .lastname("Administrator")
                    .email("tech.dennis.kenda@gmail.com")
                    .username("tech.dennis.kenda@gmail.com")
                    .phoneNumber("254703180140")
                    .password(passwordEncoder.encode("Pass123*"))
                    .role(Role.SUPER_ADMIN)
                    .usrStatus(UserStatus.ACTIVE)
                    .createdDate(LocalDateTime.now())
                    .build();

            userRepository.save(superAdmin);
        }
    }
}