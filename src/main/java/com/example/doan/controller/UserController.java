package com.example.doan.controller;

import com.example.doan.entity.Order;
import com.example.doan.entity.User;
import com.example.doan.repository.OrderRepository;
import com.example.doan.repository.UserRepository;
import com.example.doan.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserRepository userRepository;
    private final OrderRepository orderRepository;

    // =========================
    // GET ALL USERS (READ-ONLY FOR ADMIN)
    // =========================
    @GetMapping
    public ResponseEntity<ApiResponse<List<User>>> getAllUsers() {
        List<User> users = userRepository.findAll();
        ApiResponse<List<User>> response = ApiResponse.<List<User>>builder()
                .timestamp(LocalDateTime.now())
                .status(HttpStatus.OK.value())
                .message("Get all users success")
                .data(users)
                .build();
        return ResponseEntity.ok(response);
    }

    // =========================
    // GET ORDERS PLACED BY A CUSTOMER
    // =========================
    @GetMapping("/{id}/orders")
    public ResponseEntity<ApiResponse<List<Order>>> getUserOrders(@PathVariable Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy khách hàng này."));

        List<Order> orders = orderRepository.findByEmailIgnoreCaseOrderByCreatedAtDesc(user.getEmail());
        ApiResponse<List<Order>> response = ApiResponse.<List<Order>>builder()
                .timestamp(LocalDateTime.now())
                .status(HttpStatus.OK.value())
                .message("Get customer orders success")
                .data(orders)
                .build();
        return ResponseEntity.ok(response);
    }

    // =========================
    // LOCK / UNLOCK CUSTOMER ACCOUNT
    // =========================
    @PutMapping("/{id}/lock-status")
    public ResponseEntity<ApiResponse<User>> updateLockStatus(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Boolean> body
    ) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy khách hàng này."));

        if ("ADMIN".equalsIgnoreCase(user.getRole())) {
            throw new IllegalArgumentException("Không thể khóa tài khoản Quản trị viên.");
        }

        Boolean requestedStatus = (body != null)
                ? (body.get("enabled") != null ? body.get("enabled") : body.get("accountNonLocked"))
                : null;
        Boolean nextStatus = (requestedStatus != null)
                ? requestedStatus
                : !Boolean.TRUE.equals(user.getEnabled());

        user.setEnabled(nextStatus);
        user.setUpdatedAt(LocalDateTime.now());
        userRepository.save(user);

        ApiResponse<User> response = ApiResponse.<User>builder()
                .timestamp(LocalDateTime.now())
                .status(HttpStatus.OK.value())
                .message(nextStatus ? "Đã mở khóa tài khoản khách hàng." : "Đã khóa tài khoản khách hàng.")
                .data(user)
                .build();
        return ResponseEntity.ok(response);
    }
}
