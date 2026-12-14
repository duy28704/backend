package com.example.doan.service;

import com.example.doan.dto.LoginRequest;
import com.example.doan.dto.RegisterRequest;
import com.example.doan.entity.User;
import com.example.doan.repository.UserRepository;
import com.example.doan.response.ApiResponse;
import com.example.doan.response.AuthResponse;
import com.example.doan.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private AuthenticationManager authenticationManager;

    @InjectMocks
    private AuthService authService;

    @Test
    void registerCreatesCustomerAndReturnsJwtDirectly() {
        RegisterRequest req = new RegisterRequest();
        req.setName("Nguyen Van A");
        req.setEmail("vana@example.com");
        req.setPassword("secret123");
        req.setPhone("0912345678");

        when(userRepository.existsByEmail("vana@example.com")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("encoded-pass");
        when(jwtUtil.generateToken("vana@example.com")).thenReturn("access-jwt");
        when(jwtUtil.generateRefreshToken("vana@example.com")).thenReturn("refresh-jwt");

        ApiResponse<AuthResponse> resp = authService.register(req);

        assertEquals(201, resp.getStatus());
        assertEquals("Register Success", resp.getMessage());
        assertNotNull(resp.getData());
        assertEquals("access-jwt", resp.getData().getAccessToken());
        assertEquals("refresh-jwt", resp.getData().getRefreshToken());
        assertEquals("CUSTOMER", resp.getData().getRole());
        verify(userRepository).save(any(User.class));
    }

    @Test
    void registerRejectsDuplicateEmail() {
        RegisterRequest req = new RegisterRequest();
        req.setEmail("existing@example.com");
        req.setPassword("secret123");

        when(userRepository.existsByEmail("existing@example.com")).thenReturn(true);

        RuntimeException ex = assertThrows(RuntimeException.class, () -> authService.register(req));
        assertEquals("Email đã được sử dụng.", ex.getMessage());
        verify(userRepository, never()).save(any());
    }

    @Test
    void loginAuthenticatesAndReturnsJwtDirectly() {
        LoginRequest req = new LoginRequest();
        req.setEmail("admin@nexus.vn");
        req.setPassword("Admin123");

        User admin = User.builder()
                .userId(1L)
                .email("admin@nexus.vn")
                .name("Admin")
                .role("ADMIN")
                .enabled(true)
                .build();

        when(userRepository.findByEmail("admin@nexus.vn")).thenReturn(Optional.of(admin));
        when(jwtUtil.generateToken("admin@nexus.vn")).thenReturn("admin-access-jwt");
        when(jwtUtil.generateRefreshToken("admin@nexus.vn")).thenReturn("admin-refresh-jwt");

        ApiResponse<AuthResponse> resp = authService.login(req);

        assertEquals(200, resp.getStatus());
        assertEquals("Login Success", resp.getMessage());
        assertEquals("admin-access-jwt", resp.getData().getAccessToken());
        assertEquals("ADMIN", resp.getData().getRole());
        assertTrue(resp.getData().getPermissions().contains("product.create"));
        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
    }

    @Test
    void loginRejectsLockedAccount() {
        LoginRequest req = new LoginRequest();
        req.setEmail("locked@example.com");
        req.setPassword("secret123");

        User lockedUser = User.builder()
                .userId(2L)
                .email("locked@example.com")
                .role("CUSTOMER")
                .enabled(false)
                .build();

        when(userRepository.findByEmail("locked@example.com")).thenReturn(Optional.of(lockedUser));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> authService.login(req));
        assertTrue(ex.getMessage().contains("bị khóa"));
        verify(authenticationManager, never()).authenticate(any());
    }
}
