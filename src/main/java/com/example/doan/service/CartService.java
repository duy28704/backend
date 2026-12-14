package com.example.doan.service;

import com.example.doan.entity.CartItem;
import com.example.doan.entity.User;

import java.util.List;

public interface CartService {
    List<CartItem> getCart(User user);
    List<CartItem> addToCart(User user, Long productId, Integer quantity);
    List<CartItem> updateQuantity(User user, Long productId, Integer quantity);
    List<CartItem> removeItem(User user, Long productId);
    void clearCart(User user);
}
