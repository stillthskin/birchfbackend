package com.birch.site.user;

import lombok.AllArgsConstructor;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@AllArgsConstructor
public class UserService {

    private final UserRepository repo;

    public User findById(BigDecimal userId) {
        return repo.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found: " + userId));
    }

    public User findUserByEmail(String email){
        return repo.findByEmail(email).orElseThrow();
    }
}
