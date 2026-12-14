package com.example.doan.service.impl;

import com.example.doan.entity.CartItem;
import com.example.doan.entity.Product;
import com.example.doan.entity.User;
import com.example.doan.repository.CartItemRepository;
import com.example.doan.repository.ProductRepository;
import com.example.doan.service.CartService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class CartServiceImpl implements CartService {

    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;

    @Override
    public List<CartItem> getCart(User user) {
        log.info("Lấy thông tin giỏ hàng của người dùng: {}", user.getEmail());
        return cartItemRepository.findByUser(user);
    }

    @Override
    @Transactional
    public List<CartItem> addToCart(User user, Long productId, Integer quantity) {
        log.info("Thêm sản phẩm vào giỏ hàng cho người dùng '{}': ID sản phẩm={}, số lượng={}", 
                user.getEmail(), productId, quantity);
                
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> {
                    log.warn("Không tìm thấy sản phẩm ID={} khi thêm vào giỏ hàng của người dùng '{}'", productId, user.getEmail());
                    return new RuntimeException("Product not found with id: " + productId);
                });

        Optional<CartItem> existingItemOpt = cartItemRepository
                .findByUserAndProductId(user, productId);

        Double finalPrice = parsePrice(product.getPrice());

        if (existingItemOpt.isPresent()) {
            CartItem existingItem = existingItemOpt.get();
            int newQuantity = existingItem.getQuantity() + quantity;
            existingItem.setQuantity(newQuantity);
            existingItem.setPrice(finalPrice);
            existingItem.setSubtotal(finalPrice * newQuantity);
            cartItemRepository.save(existingItem);
            log.info("Đã cập nhật số lượng cho sản phẩm ID={} trong giỏ hàng: số lượng mới={}", productId, newQuantity);
        } else {
            CartItem newItem = CartItem.builder()
                    .user(user)
                    .product(product)
                    .quantity(quantity)
                    .price(finalPrice)
                    .subtotal(finalPrice * quantity)
                    .build();
            cartItemRepository.save(newItem);
            log.info("Đã tạo mới vật phẩm sản phẩm ID={} trong giỏ hàng", productId);
        }

        return getCart(user);
    }

    @Override
    @Transactional
    public List<CartItem> updateQuantity(User user, Long productId, Integer quantity) {
        log.info("Cập nhật số lượng sản phẩm ID={} trong giỏ hàng của '{}' thành: {}", 
                productId, user.getEmail(), quantity);
                
        Optional<CartItem> itemOpt = cartItemRepository
                .findByUserAndProductId(user, productId);

        if (itemOpt.isPresent()) {
            CartItem item = itemOpt.get();
            if (quantity <= 0) {
                cartItemRepository.delete(item);
                log.info("Xóa hoàn toàn sản phẩm ID={} ra khỏi giỏ hàng do số lượng <= 0", productId);
            } else {
                item.setQuantity(quantity);
                Double finalPrice = parsePrice(item.getProduct().getPrice());
                item.setPrice(finalPrice);
                item.setSubtotal(finalPrice * quantity);
                cartItemRepository.save(item);
                log.info("Đã cập nhật số lượng mới trong giỏ hàng thành công");
            }
        } else {
            log.warn("Không tìm thấy sản phẩm ID={} trong giỏ hàng của người dùng '{}' để cập nhật", 
                    productId, user.getEmail());
        }

        return getCart(user);
    }

    @Override
    @Transactional
    public List<CartItem> removeItem(User user, Long productId) {
        log.info("Xóa sản phẩm ID={} khỏi giỏ hàng của người dùng: {}", productId, user.getEmail());
        cartItemRepository.deleteByUserAndProductId(user, productId);
        return getCart(user);
    }

    @Override
    @Transactional
    public void clearCart(User user) {
        log.info("Xóa sạch toàn bộ giỏ hàng của người dùng: {}", user.getEmail());
        cartItemRepository.deleteByUser(user);
    }

    private Double parsePrice(Double price) {
        return price != null ? price : 0.0;
    }
}
