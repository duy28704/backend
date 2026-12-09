package com.example.doan.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class AiChatResponse {
    private String reply;
    private List<RecommendedProduct> recommendations;
    private List<String> suggestedPrompts;
    private String source; // "GEMINI_AI" or "SMART_ENGINE"
    private String modelName;
    private Boolean cached;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class RecommendedProduct {
        private Long id;
        private String slug;
        private String name;
        private Double price;
        private String image;
        private String brand;
        private String ram;
        private String storage;
        private String screen;
        private Integer stockQuantity;
        private String reason;
    }
}
