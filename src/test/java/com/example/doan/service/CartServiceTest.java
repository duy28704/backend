package com.example.doan.service;

import com.example.doan.dto.OrderItemDto;
import com.example.doan.entity.CartItem;
import com.example.doan.entity.Laptop;
import com.example.doan.entity.User;
import com.example.doan.repository.CartItemRepository;
import com.example.doan.repository.ProductRepository;
import com.example.doan.service.impl.CartServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    @Mock
    private CartItemRepository cartItemRepository;

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private CartServiceImpl cartService;

    private User createUser() {
        User user = new User();
        user.setUserId(10L);
        user.setEmail("customer@example.com");
        return user;
    }

    private Laptop createLaptop(Long id, double price) {
        Laptop laptop = new Laptop();
        laptop.setProductId(id);
        laptop.setName("Lenovo Yoga Slim 7");
        laptop.setPrice(price);
        return laptop;
    }

    @Test
    void addToCartCreatesNewAndAccumulatesByUserAndProductWithoutConfigMarkup() {
        User user = createUser();
        Laptop laptop = createLaptop(1L, 29890000.0);

        when(productRepository.findById(1L)).thenReturn(Optional.of(laptop));
        when(cartItemRepository.findByUserAndProductId(user, 1L)).thenReturn(Optional.empty());
        when(cartItemRepository.findByUser(user)).thenReturn(List.of());

        cartService.addToCart(user, 1L, 2);

        ArgumentCaptor<CartItem> captor = ArgumentCaptor.forClass(CartItem.class);
        verify(cartItemRepository).save(captor.capture());
        CartItem saved = captor.getValue();
        assertEquals(2, saved.getQuantity());
        assertEquals(29890000.0, saved.getPrice());
        assertEquals(59780000.0, saved.getSubtotal());

        CartItem existing = CartItem.builder()
                .cartItemId(5L)
                .user(user)
                .product(laptop)
                .quantity(2)
                .price(29890000.0)
                .subtotal(59780000.0)
                .build();
        when(cartItemRepository.findByUserAndProductId(user, 1L)).thenReturn(Optional.of(existing));

        cartService.addToCart(user, 1L, 1);

        assertEquals(3, existing.getQuantity());
        assertEquals(29890000.0, existing.getPrice());
        assertEquals(89670000.0, existing.getSubtotal());
        verify(cartItemRepository, times(2)).save(any(CartItem.class));
    }

    @Test
    void updateQuantityUpdatesOrDeletesWhenZeroOrNegative() {
        User user = createUser();
        Laptop laptop = createLaptop(1L, 29890000.0);
        CartItem existing = CartItem.builder()
                .cartItemId(5L)
                .user(user)
                .product(laptop)
                .quantity(1)
                .price(29890000.0)
                .subtotal(29890000.0)
                .build();

        when(cartItemRepository.findByUserAndProductId(user, 1L)).thenReturn(Optional.of(existing));
        when(cartItemRepository.findByUser(user)).thenReturn(List.of(existing));

        cartService.updateQuantity(user, 1L, 3);
        assertEquals(3, existing.getQuantity());
        assertEquals(89670000.0, existing.getSubtotal());
        verify(cartItemRepository).save(existing);

        cartService.updateQuantity(user, 1L, 0);
        verify(cartItemRepository).delete(existing);
    }

    @Test
    void removeItemDeletesByUserAndProductId() {
        User user = createUser();
        when(cartItemRepository.findByUser(user)).thenReturn(List.of());

        cartService.removeItem(user, 1L);

        verify(cartItemRepository).deleteByUserAndProductId(user, 1L);
    }

    @Test
    void orderItemDtoIgnoresLegacyConfigurationProperty() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        String legacyJson = "[{\"id\":1,\"quantity\":2,\"name\":\"Lenovo Yoga Slim 7\",\"price\":29890000,\"configuration\":\"Standard\",\"image\":\"/img.png\"}]";

        List<OrderItemDto> parsed = mapper.readValue(
                legacyJson,
                mapper.getTypeFactory().constructCollectionType(List.class, OrderItemDto.class)
        );

        assertEquals(1, parsed.size());
        assertEquals(1L, parsed.get(0).getId());
        assertEquals(2, parsed.get(0).getQuantity());
        assertEquals(29890000.0, parsed.get(0).getPrice());
    }
}
