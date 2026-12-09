package com.example.doan.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatHistoryMessageDto {
    private Long id;
    private String role;
    private String text;
    private List<AiChatResponse.RecommendedProduct> recommendations;
    private List<String> suggestedPrompts;
    private String source;
    private String modelName;
    private LocalDateTime createdAt;
}
