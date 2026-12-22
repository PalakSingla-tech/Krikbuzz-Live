package com.krikbuzz.mapper;

import com.krikbuzz.dto.AuthDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import com.krikbuzz.entity.User;

@Component
@RequiredArgsConstructor
public class UserMapper {
    private final PasswordEncoder passwordEncoder;

    public User toEntity(AuthDtos.SignupRequest req) {
        return User.builder()
                .email(req.email())
                .passwordHash(passwordEncoder.encode(req.password()))
                .name(req.name().trim())
                .role("FAN")
                .build();
    }
}
