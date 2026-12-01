package com.example.doan.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompareAdviceResponse {
    private Long recommendedProductId;
    private String recommendedProductName;
    private String summary;
    private String verdict;
    private String source; // "GEMINI_AI" or "SMART_ENGINE"
    private List<ProductInsight> insights;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProductInsight {
        private Long productId;
        private String productName;
        private Integer score; // 0 - 100
        private List<String> pros;
        private List<String> cons;
        private String bestFor;
    }
}
