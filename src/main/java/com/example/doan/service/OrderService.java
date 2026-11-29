package com.example.doan.service;

import com.example.doan.dto.OrderItemDto;
import com.example.doan.entity.Order;
import com.example.doan.entity.Laptop;
import com.example.doan.entity.InventoryTransaction;
import com.example.doan.entity.User;
import com.example.doan.repository.CartItemRepository;
import com.example.doan.repository.OrderRepository;
import com.example.doan.repository.UserRepository;
import com.example.doan.repository.LaptopRepository;
import com.example.doan.repository.InventoryTransactionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Random;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final CartItemRepository cartItemRepository;
    private final LaptopRepository laptopRepository;
    private final InventoryTransactionRepository inventoryTransactionRepository;
    private final ObjectMapper objectMapper;
    private final VnPayService vnPayService;
    private final NotificationService notificationService;
    private final SearchService searchService;

    @Transactional
    public Order checkout(Order order, HttpServletRequest request) {
        log.info("Bắt đầu xử lý thanh toán đơn hàng cho email người dùng: {}", order.getEmail());
        
        // Generate custom order ID like NX-xxxxx
        String orderId = "NX-" + (10000 + new Random().nextInt(90000));
        order.setOrderId(orderId);
        order.setOrderDate(java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));

        userRepository.findByEmail(order.getEmail()).ifPresent(u -> order.setUserId(u.getUserId()));
        
        if ("vnpay".equalsIgnoreCase(order.getPaymentMethod())) {
            order.setStatus("Chờ thanh toán");
        } else {
            order.setStatus("Chờ xác nhận");
        }

        // Chống bán vượt tồn kho & trừ tồn kho
        try {
            List<OrderItemDto> items = objectMapper.readValue(
                    order.getItemsJson(),
                    objectMapper.getTypeFactory().constructCollectionType(List.class, OrderItemDto.class)
            );

            // Bước 1: Kiểm tra tồn kho của tất cả sản phẩm
            for (OrderItemDto item : items) {
                Laptop laptop = laptopRepository.findById(item.getId())
                        .orElseThrow(() -> {
                            log.error("Thanh toán thất bại: Không tìm thấy sản phẩm với ID {}", item.getId());
                            return new IllegalArgumentException("Không tìm thấy sản phẩm với ID: " + item.getId());
                        });

                int stock = laptop.getStockQuantity() != null ? laptop.getStockQuantity() : 0;
                if (stock < item.getQuantity()) {
                    log.warn("Thanh toán thất bại: Sản phẩm '{}' (ID {}) không đủ tồn kho. Yêu cầu: {}, Hiện có: {}", 
                            laptop.getName(), laptop.getProductId(), item.getQuantity(), stock);
                    throw new IllegalArgumentException("Sản phẩm '" + laptop.getName() + "' chỉ còn lại " + stock + " sản phẩm trong kho. Vui lòng giảm số lượng đặt hàng!");
                }
            }

            // Bước 2: Thực hiện trừ kho và ghi lịch sử giao dịch
            for (OrderItemDto item : items) {
                Laptop laptop = laptopRepository.findById(item.getId()).get();
                int previousStock = laptop.getStockQuantity() != null ? laptop.getStockQuantity() : 0;
                int newStock = previousStock - item.getQuantity();

                laptop.setStockQuantity(newStock);
                laptopRepository.save(laptop);
                searchService.indexProduct(laptop);
                
                log.info("Đã khấu trừ tồn kho của sản phẩm '{}' (ID {}): {} -> {}", laptop.getName(), laptop.getProductId(), previousStock, newStock);

                InventoryTransaction transaction = InventoryTransaction.builder()
                        .productId(laptop.getProductId())
                        .productName(laptop.getName())
                        .type("EXPORT")
                        .quantityChanged(-item.getQuantity())
                        .previousStock(previousStock)
                        .newStock(newStock)
                        .note("Khách hàng đặt hàng, mã đơn: #" + orderId)
                        .createdBy("SYSTEM")
                        .build();

                inventoryTransactionRepository.save(transaction);

                // Cảnh báo tồn kho nếu < 5 sản phẩm
                if (newStock < 5) {
                    notificationService.notifyAllAdmins(
                            "Cảnh báo tồn kho: " + laptop.getName(),
                            "Sản phẩm '" + laptop.getName() + "' (ID " + laptop.getProductId() + ") chỉ còn " + newStock + " chiếc trong kho!",
                            com.example.doan.entity.NotificationType.INVENTORY,
                            String.valueOf(laptop.getProductId()),
                            "/admin/products"
                    );
                }
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.error("Có lỗi xảy ra khi kiểm tra tồn kho cho việc thanh toán đơn hàng: ", e);
            throw new RuntimeException("Lỗi xử lý kiểm tra tồn kho đơn hàng: " + e.getMessage(), e);
        }

        Order savedOrder = orderRepository.save(order);
        log.info("Tạo đơn hàng thành công: Mã đơn={}, Tổng tiền={}, Số lượng sản phẩm={}", savedOrder.getOrderId(), savedOrder.getTotal(), savedOrder.getItemsJson() != null ? "JSON" : "0");

        // Gửi thông báo cho khách hàng & Admin
        try {
            Optional<User> userOpt = userRepository.findByEmail(order.getEmail());
            String username = userOpt.isPresent() ? userOpt.get().getUsername() : order.getEmail();

            notificationService.createNotification(
                    username,
                    "Đặt hàng thành công #" + savedOrder.getOrderId(),
                    "Đơn hàng #" + savedOrder.getOrderId() + " trị giá " + String.format("%,d", Math.round(savedOrder.getTotal())) + "đ đã được khởi tạo thành công.",
                    com.example.doan.entity.NotificationType.ORDER,
                    savedOrder.getOrderId(),
                    "/profile"
            );

            notificationService.notifyAllAdmins(
                    "Đơn hàng mới #" + savedOrder.getOrderId(),
                    "Khách hàng " + savedOrder.getCustomerName() + " vừa đặt đơn hàng #" + savedOrder.getOrderId() + " trị giá " + String.format("%,d", Math.round(savedOrder.getTotal())) + "đ.",
                    com.example.doan.entity.NotificationType.ORDER,
                    savedOrder.getOrderId(),
                    "/admin/orders"
            );
        } catch (Exception e) {
            log.error("Lỗi khi tạo thông báo đặt hàng: {}", e.getMessage());
        }

        if ("vnpay".equalsIgnoreCase(savedOrder.getPaymentMethod())) {
            String paymentUrl = vnPayService.createPaymentUrl(savedOrder.getOrderId(), savedOrder.getTotal(), request);
            savedOrder.setPaymentUrl(paymentUrl);
        }

        // Clear user's database cart after successful order creation
        try {
            Optional<User> userOpt = userRepository.findByEmail(order.getEmail());
            if (userOpt.isPresent()) {
                cartItemRepository.deleteByUser(userOpt.get());
                log.info("Đã xóa giỏ hàng trong cơ sở dữ liệu cho email người dùng: {}", order.getEmail());
            }
        } catch (Exception e) {
            log.error("Lỗi khi xóa giỏ hàng trong cơ sở dữ liệu cho email người dùng: {}", order.getEmail(), e);
        }

        return savedOrder;
    }

    @Transactional
    public void updatePaymentStatus(String orderId, String status, String transactionRef) {
        log.info("Cập nhật trạng thái thanh toán cho đơn hàng: {} thành {}", orderId, status);
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> {
                    log.error("Không tìm thấy đơn hàng để cập nhật trạng thái: {}", orderId);
                    return new IllegalArgumentException("Không tìm thấy đơn hàng: " + orderId);
                });
        String previousStatus = order.getStatus();
        if (transactionRef != null && !transactionRef.isBlank()) {
            order.setTransactionRef(transactionRef);
        }
        if ("Thanh toán thất bại".equalsIgnoreCase(status)
                && !"Thanh toán thất bại".equalsIgnoreCase(previousStatus)
                && !"Đã hủy".equalsIgnoreCase(previousStatus)) {
            restoreStockForOrder(order, "VNPAY", "Hoàn kho do thanh toán VNPAY thất bại, mã đơn: #" + orderId);
        }
        order.setStatus(status);
        order.setUpdatedAt(java.time.Instant.now());
        order.setUpdatedBy("VNPAY");
        orderRepository.save(order);
    }

    public List<Order> getHistory(String email) {
        log.info("Đang lấy lịch sử đơn hàng cho email người dùng: {}", email);
        return orderRepository.findByEmailIgnoreCaseOrderByCreatedAtDesc(email);
    }

    public List<Order> getAllOrders() {
        return orderRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional
    public Order updateOrderStatus(String orderId, String newStatus, String updatedBy) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đơn hàng: " + orderId));
        if ("Đã hủy".equalsIgnoreCase(order.getStatus())) {
            throw new IllegalArgumentException("Không thể cập nhật trạng thái đơn hàng đã hủy.");
        }
        order.setStatus(newStatus);
        order.setUpdatedAt(java.time.Instant.now());
        order.setUpdatedBy(updatedBy);
        Order saved = orderRepository.save(order);

        try {
            String username = userRepository.findByEmail(order.getEmail())
                    .map(User::getUsername)
                    .orElse(order.getEmail());
            notificationService.createNotification(
                    username,
                    "Cập nhật đơn hàng #" + orderId,
                    "Đơn hàng #" + orderId + " đã được chuyển sang trạng thái: " + newStatus,
                    com.example.doan.entity.NotificationType.ORDER,
                    orderId,
                    "/profile"
            );
        } catch (Exception e) {
            log.warn("Lỗi gửi thông báo cập nhật đơn hàng: {}", e.getMessage());
        }
        return saved;
    }

    @Transactional
    public Order cancelOrder(String orderId, String reason, User currentUser) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đơn hàng: " + orderId));

        boolean canManage = currentUser != null && currentUser.getAuthorities().stream()
                .anyMatch(a -> "order.manage".equals(a.getAuthority()));

        if (!canManage && (currentUser == null || !order.getEmail().equalsIgnoreCase(currentUser.getEmail()))) {
            throw new IllegalArgumentException("Bạn không có quyền hủy đơn hàng này.");
        }

        String currentStatus = order.getStatus() != null ? order.getStatus() : "";
        if ("Đã hủy".equalsIgnoreCase(currentStatus)) {
            throw new IllegalArgumentException("Đơn hàng này đã được hủy trước đó.");
        }
        if ("Hoàn tất".equalsIgnoreCase(currentStatus)) {
            throw new IllegalArgumentException("Không thể hủy đơn hàng đã hoàn tất.");
        }
        if (!canManage && !"Chờ xác nhận".equalsIgnoreCase(currentStatus) && !"Chờ thanh toán".equalsIgnoreCase(currentStatus)) {
            throw new IllegalArgumentException("Bạn chỉ có thể hủy đơn hàng khi đang ở trạng thái Chờ xác nhận hoặc Chờ thanh toán.");
        }

        String actor = currentUser != null ? currentUser.getUsername() : "SYSTEM";
        String noteText = "Hoàn kho do hủy đơn #" + orderId + (reason != null && !reason.isBlank() ? " - Lý do: " + reason : "");
        if (!"Thanh toán thất bại".equalsIgnoreCase(currentStatus)) {
            restoreStockForOrder(order, actor, noteText);
        }

        order.setStatus("Đã hủy");
        order.setUpdatedAt(java.time.Instant.now());
        order.setUpdatedBy(actor);
        Order saved = orderRepository.save(order);

        try {
            String username = userRepository.findByEmail(order.getEmail())
                    .map(User::getUsername)
                    .orElse(order.getEmail());
            notificationService.createNotification(
                    username,
                    "Đơn hàng #" + orderId + " đã bị hủy",
                    "Đơn hàng #" + orderId + " đã được hủy." + (reason != null && !reason.isBlank() ? " Lý do: " + reason : ""),
                    com.example.doan.entity.NotificationType.ORDER,
                    orderId,
                    "/profile"
            );
        } catch (Exception e) {
            log.warn("Lỗi gửi thông báo hủy đơn hàng: {}", e.getMessage());
        }
        return saved;
    }

    private void restoreStockForOrder(Order order, String actor, String noteText) {
        if (order.getItemsJson() == null || order.getItemsJson().isBlank()) return;
        try {
            List<OrderItemDto> items = objectMapper.readValue(
                    order.getItemsJson(),
                    objectMapper.getTypeFactory().constructCollectionType(List.class, OrderItemDto.class)
            );
            for (OrderItemDto item : items) {
                laptopRepository.findById(item.getId()).ifPresent(laptop -> {
                    int prev = laptop.getStockQuantity() != null ? laptop.getStockQuantity() : 0;
                    int next = prev + item.getQuantity();
                    laptop.setStockQuantity(next);
                    laptopRepository.save(laptop);
                    searchService.indexProduct(laptop);

                    inventoryTransactionRepository.save(InventoryTransaction.builder()
                            .productId(laptop.getProductId())
                            .productName(laptop.getName())
                            .type("RETURN")
                            .quantityChanged(item.getQuantity())
                            .previousStock(prev)
                            .newStock(next)
                            .note(noteText)
                            .createdBy(actor)
                            .build());
                });
            }
        } catch (Exception e) {
            log.error("Lỗi khi hoàn kho cho đơn hàng {}: {}", order.getOrderId(), e.getMessage());
        }
    }
}
