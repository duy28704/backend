package com.example.doan.service;

import com.example.doan.dto.LoginRequest;
import com.example.doan.dto.RefreshTokenRequest;
import com.example.doan.dto.RegisterRequest;
import com.example.doan.dto.UpdateProfileRequest;
import com.example.doan.entity.User;
import com.example.doan.repository.UserRepository;
import com.example.doan.response.ApiResponse;
import com.example.doan.response.AuthResponse;
import com.example.doan.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AuthenticationManager authenticationManager;

    // =========================
    // REGISTER (1-STEP)
    // =========================
    public ApiResponse<AuthResponse> register(
            RegisterRequest request
    ) {
        String email = request.getEmail();
        if (email == null || email.trim().isEmpty()) {
            log.warn("Đăng ký thất bại: email bị trống");
            throw new RuntimeException("Email là bắt buộc.");
        }
        email = email.trim();

        if (request.getPassword() == null || request.getPassword().isEmpty()) {
            log.warn("Đăng ký thất bại: mật khẩu bị trống");
            throw new RuntimeException("Mật khẩu là bắt buộc.");
        }

        if (userRepository.existsByEmail(email)) {
            log.warn("Đăng ký thất bại: email này đã tồn tại trên hệ thống: {}", email);
            throw new RuntimeException("Email đã được sử dụng.");
        }

        String name = request.getName() != null ? request.getName() : request.getFullName();
        if (name == null || name.trim().isEmpty()) {
            name = "User";
        }
        String joinedDate = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));

        User user = User.builder()
                .email(email)
                .name(name)
                .phone(request.getPhone())
                .password(passwordEncoder.encode(request.getPassword()))
                .role("CUSTOMER")
                .enabled(true)
                .avatarUrl("https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?auto=format&fit=crop&q=80&w=150")
                .joinedDate(joinedDate)
                .build();

        userRepository.save(user);
        log.info("Khởi tạo đăng ký người dùng mới thành công: email={}", email);

        String accessToken = jwtUtil.generateToken(user.getUsername());
        String refreshToken = jwtUtil.generateRefreshToken(user.getUsername());

        AuthResponse authResponse = AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .role(user.getRole())
                .permissions(user.getActivePermissions())
                .username(user.getUsername())
                .email(user.getEmail())
                .name(user.getName())
                .phone(user.getPhone())
                .address(user.getAddress())
                .dob(user.getDob())
                .gender(user.getGender())
                .avatarUrl(user.getAvatarUrl())
                .joinedDate(user.getJoinedDate())
                .message("Register Success")
                .build();

        return ApiResponse.<AuthResponse>builder()
                .timestamp(LocalDateTime.now())
                .status(201)
                .message("Register Success")
                .data(authResponse)
                .build();
    }

    // =========================
    // LOGIN (1-STEP)
    // =========================
    public ApiResponse<AuthResponse> login(
            LoginRequest request
    ) {
        String identifier = request.getEmail() != null ? request.getEmail().trim() : request.getUsername();
        if (identifier == null || identifier.isEmpty()) {
            log.warn("Đăng nhập thất bại: thiếu thông tin email");
            throw new RuntimeException("Email là bắt buộc.");
        }

        log.info("Bắt đầu xử lý đăng nhập cho tài khoản: {}", identifier);
        User user = userRepository.findByEmail(identifier)
                .orElseThrow(() -> {
                    log.warn("Đăng nhập thất bại: Không tìm thấy tài khoản với email: {}", identifier);
                    return new RuntimeException("Tài khoản không tồn tại trên hệ thống. Vui lòng đăng ký tài khoản mới.");
                });

        if (!user.isEnabled()) {
            log.warn("Đăng nhập thất bại: Tài khoản đã bị khóa: {}", user.getUsername());
            throw new RuntimeException("Tài khoản của bạn đã bị khóa. Vui lòng liên hệ quản trị viên.");
        }

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            user.getUsername(),
                            request.getPassword()
                    )
            );
        } catch (Exception e) {
            log.warn("Đăng nhập thất bại: Mật khẩu không chính xác cho người dùng={}", user.getUsername());
            throw new RuntimeException("Mật khẩu đăng nhập không chính xác. Vui lòng kiểm tra lại.");
        }

        String accessToken = jwtUtil.generateToken(user.getUsername());
        String refreshToken = jwtUtil.generateRefreshToken(user.getUsername());

        AuthResponse authResponse = AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .role(user.getRole())
                .permissions(user.getActivePermissions())
                .username(user.getUsername())
                .email(user.getEmail())
                .name(user.getName())
                .phone(user.getPhone())
                .address(user.getAddress())
                .dob(user.getDob())
                .gender(user.getGender())
                .avatarUrl(user.getAvatarUrl())
                .joinedDate(user.getJoinedDate())
                .message("Login Success")
                .build();

        return ApiResponse.<AuthResponse>builder()
                .timestamp(LocalDateTime.now())
                .status(200)
                .message("Login Success")
                .data(authResponse)
                .build();
    }

    // =========================
    // LOGOUT
    // =========================
    public ApiResponse<?> logout(
            String token
    ) {
        String username = null;
        try {
            if (token != null && token.startsWith("Bearer ")) {
                username = jwtUtil.extractUsername(token.substring(7));
            }
        } catch (Exception e) {
            // Bỏ qua lỗi phân tích mã token khi đăng xuất
        }
        log.info("Yêu cầu đăng xuất tài khoản: người dùng={}", (username != null ? username : "không xác định"));
        return ApiResponse.builder()
                .timestamp(LocalDateTime.now())
                .status(200)
                .message("Logout Success")
                .data(null)
                .build();
    }

    // =========================
    // UPDATE PROFILE
    // =========================
    public ApiResponse<AuthResponse> updateProfile(
            String token,
            UpdateProfileRequest request
    ) {
        if (token != null && token.startsWith("Bearer ")) {
            token = token.substring(7);
        }
        
        String username = jwtUtil.extractUsername(token);
        log.info("Bắt đầu xử lý cập nhật thông tin hồ sơ cho người dùng={}", username);
        
        User user = userRepository.findByEmail(username)
                .orElseThrow(() -> {
                    log.warn("Cập nhật hồ sơ thất bại: không tìm thấy tài khoản cho email={}", username);
                    return new RuntimeException("Không tìm thấy tài khoản người dùng.");
                });

        if (request.getName() != null) {
            user.setName(request.getName());
        }
        if (request.getPhone() != null) {
            user.setPhone(request.getPhone());
        }
        if (request.getAddress() != null) {
            user.setAddress(request.getAddress());
        }
        if (request.getDob() != null) {
            user.setDob(request.getDob());
        }
        if (request.getGender() != null) {
            user.setGender(request.getGender());
        }
        if (request.getAvatarUrl() != null) {
            user.setAvatarUrl(request.getAvatarUrl());
        }
        user.setUpdatedAt(LocalDateTime.now());

        userRepository.save(user);
        log.info("Cập nhật thông tin hồ sơ người dùng thành công: {}", user.getUsername());

        AuthResponse authResponse = AuthResponse.builder()
                .accessToken(token)
                .role(user.getRole())
                .permissions(user.getActivePermissions())
                .username(user.getUsername())
                .email(user.getEmail())
                .name(user.getName())
                .phone(user.getPhone())
                .address(user.getAddress())
                .dob(user.getDob())
                .gender(user.getGender())
                .avatarUrl(user.getAvatarUrl())
                .joinedDate(user.getJoinedDate())
                .message("Update Profile Success")
                .build();

        return ApiResponse.<AuthResponse>builder()
                .timestamp(LocalDateTime.now())
                .status(200)
                .message("Update Profile Success")
                .data(authResponse)
                .build();
    }

    // =========================
    // REFRESH TOKEN
    // =========================
    public ApiResponse<AuthResponse> refreshToken(
            RefreshTokenRequest request
    ) {
        String username = jwtUtil.extractUsername(request.getRefreshToken());
        log.info("Bắt đầu xử lý làm mới mã token cho người dùng={}", username);

        User user = userRepository.findByEmail(username)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy tài khoản người dùng."));

        String newAccessToken = jwtUtil.generateToken(username);
        log.info("Làm mới mã token thành công cho người dùng={}", username);

        AuthResponse response = AuthResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(request.getRefreshToken())
                .role(user.getRole())
                .permissions(user.getActivePermissions())
                .username(username)
                .message("Refresh Token Success")
                .build();

        return ApiResponse.<AuthResponse>builder()
                .timestamp(LocalDateTime.now())
                .status(200)
                .message("Refresh Token Success")
                .data(response)
                .build();
    }
}


