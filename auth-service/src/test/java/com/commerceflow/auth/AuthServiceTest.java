package com.commerceflow.auth;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AuthServiceTest {
    @Test
    void registerCreatesUserAndReturnsToken() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        AuthenticationManager authManager = mock(AuthenticationManager.class);
        JwtService jwt = mock(JwtService.class);
        AuthService service = new AuthService(users, encoder, authManager, jwt);

        when(users.existsByEmail("dev@example.com")).thenReturn(false);
        when(encoder.encode("password123")).thenReturn("hash");
        when(users.save(any(AppUser.class))).thenAnswer(invocation -> {
            AppUser user = invocation.getArgument(0);
            user.id = 42L;
            return user;
        });
        when(jwt.issue(any(AppUser.class))).thenReturn("token");

        AuthResponse response = service.register(new RegisterRequest("dev@example.com", "Backend Dev", "password123", null));

        assertThat(response.userId()).isEqualTo(42L);
        assertThat(response.role()).isEqualTo("USER");
        assertThat(response.token()).isEqualTo("token");
    }

    @Test
    void profileReturnsStoredUser() {
        UserRepository users = mock(UserRepository.class);
        AuthService service = new AuthService(users, mock(PasswordEncoder.class), mock(AuthenticationManager.class), mock(JwtService.class));
        AppUser user = new AppUser();
        user.id = 1L;
        user.email = "admin@example.com";
        user.fullName = "Admin";
        user.role = Role.ADMIN;
        when(users.findById(1L)).thenReturn(Optional.of(user));

        UserProfile profile = service.profile(1L);

        assertThat(profile.email()).isEqualTo("admin@example.com");
        assertThat(profile.role()).isEqualTo("ADMIN");
    }
}
