package com.example.doan.service;

import com.example.doan.dto.AiChatRequest;
import com.example.doan.dto.AiChatResponse;
import com.example.doan.dto.ChatHistoryMessageDto;
import com.example.doan.entity.ChatMessage;
import com.example.doan.entity.Laptop;
import com.example.doan.entity.User;
import com.example.doan.repository.ChatMessageRepository;
import com.example.doan.repository.LaptopRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiChatHistoryTest {

    @Mock
    private LaptopRepository laptopRepository;

    @Mock
    private ChatMessageRepository chatMessageRepository;

    private AiChatService aiChatService;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        aiChatService = new AiChatService(laptopRepository, chatMessageRepository, objectMapper);
    }

    private Laptop sampleLaptop(Long id, String name, double price, int stock) {
        Laptop laptop = new Laptop();
        laptop.setProductId(id);
        laptop.setName(name);
        laptop.setBrand("Lenovo");
        laptop.setPrice(price);
        laptop.setStockQuantity(stock);
        laptop.setDeleted(false);
        laptop.setRam("32GB");
        laptop.setStorage("1TB SSD");
        laptop.setScreenSize("14 inch");
        laptop.setDisplayTechnology("OLED");
        laptop.setLink("laptop-" + id);
        return laptop;
    }

    @Test
    void recommendLaptops_loggedInUser_persistsUserAndAssistantMessages() {
        when(laptopRepository.findByDeleted(false)).thenReturn(List.of(
                sampleLaptop(1L, "Lenovo Yoga Slim 7 OLED 32GB", 29_890_000d, 10),
                sampleLaptop(2L, "Asus Zenbook 14 OLED 16GB", 26_500_000d, 5)
        ));
        when(chatMessageRepository.save(any(ChatMessage.class))).thenAnswer(inv -> inv.getArgument(0));

        User customer = User.builder().userId(42L).email("khach@nexus.vn").role("CUSTOMER").build();
        AiChatRequest request = new AiChatRequest("Tầm 25-30 triệu học CNTT màn OLED", List.of());

        AiChatResponse response = aiChatService.recommendLaptops(request, "127.0.0.1", customer);

        assertNotNull(response);
        assertEquals("SMART_ENGINE", response.getSource());
        assertFalse(response.getRecommendations().isEmpty());

        ArgumentCaptor<ChatMessage> captor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(chatMessageRepository, times(2)).save(captor.capture());

        List<ChatMessage> saved = captor.getAllValues();
        ChatMessage userTurn = saved.get(0);
        ChatMessage assistantTurn = saved.get(1);

        assertEquals(42L, userTurn.getUserId());
        assertEquals("user", userTurn.getRole());
        assertEquals("Tầm 25-30 triệu học CNTT màn OLED", userTurn.getContent());

        assertEquals(42L, assistantTurn.getUserId());
        assertEquals("assistant", assistantTurn.getRole());
        assertEquals(response.getReply(), assistantTurn.getContent());
        assertEquals("SMART_ENGINE", assistantTurn.getSource());
        assertNotNull(assistantTurn.getRecommendationsJson());
        assertTrue(assistantTurn.getRecommendationsJson().contains("Lenovo Yoga Slim 7"));
    }

    @Test
    void recommendLaptops_guestUser_doesNotPersistToDatabase() {
        when(laptopRepository.findByDeleted(false)).thenReturn(List.of(
                sampleLaptop(1L, "Lenovo Yoga Slim 7 OLED 32GB", 29_890_000d, 10)
        ));

        AiChatRequest request = new AiChatRequest("Tầm 25-30 triệu học CNTT", List.of());
        AiChatResponse response = aiChatService.recommendLaptops(request, "127.0.0.1", null);

        assertNotNull(response);
        verify(chatMessageRepository, never()).save(any());
    }

    @Test
    void getHistory_reversesDescRecordsToChronologicalAndDeserializesJson() throws Exception {
        String recsJson = objectMapper.writeValueAsString(List.of(
                AiChatResponse.RecommendedProduct.builder()
                        .id(1L)
                        .name("Lenovo Yoga Slim 7 OLED")
                        .price(29_890_000d)
                        .stockQuantity(10)
                        .reason("Phù hợp CNTT")
                        .build()
        ));
        String promptsJson = objectMapper.writeValueAsString(List.of("Có máy nào nhẹ hơn không?"));

        ChatMessage newerAssistant = ChatMessage.builder()
                .messageId(20L)
                .userId(42L)
                .role("assistant")
                .content("Mình gợi ý 1 mẫu:")
                .recommendationsJson(recsJson)
                .suggestedPromptsJson(promptsJson)
                .source("GEMINI_AI")
                .modelName("gemini-3.5-flash-lite")
                .createdAt(LocalDateTime.of(2026, 12, 5, 10, 0, 2))
                .build();

        ChatMessage olderUser = ChatMessage.builder()
                .messageId(19L)
                .userId(42L)
                .role("user")
                .content("Tư vấn laptop OLED")
                .createdAt(LocalDateTime.of(2026, 12, 5, 10, 0, 0))
                .build();

        when(chatMessageRepository.findTop50ByUserIdOrderByCreatedAtDescMessageIdDesc(42L))
                .thenReturn(List.of(newerAssistant, olderUser));

        List<ChatHistoryMessageDto> result = aiChatService.getHistory(42L);

        assertEquals(2, result.size());
        assertEquals("user", result.get(0).getRole());
        assertEquals("Tư vấn laptop OLED", result.get(0).getText());
        assertTrue(result.get(0).getRecommendations().isEmpty());

        assertEquals("assistant", result.get(1).getRole());
        assertEquals("GEMINI_AI", result.get(1).getSource());
        assertEquals(1, result.get(1).getRecommendations().size());
        assertEquals("Lenovo Yoga Slim 7 OLED", result.get(1).getRecommendations().get(0).getName());
        assertEquals(List.of("Có máy nào nhẹ hơn không?"), result.get(1).getSuggestedPrompts());
    }

    @Test
    void clearHistory_deletesAllMessagesForUser() {
        aiChatService.clearHistory(42L);
        verify(chatMessageRepository, times(1)).deleteAllByUserId(42L);

        aiChatService.clearHistory(null);
        verifyNoMoreInteractions(chatMessageRepository);
    }
}
