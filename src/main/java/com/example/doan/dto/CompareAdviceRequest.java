package com.example.doan.dto;

import lombok.Data;
import java.util.List;

@Data
public class CompareAdviceRequest {
    private List<Long> productIds;
    private String usageNeed;     // general, office, gaming, design, portable
    private String customPrompt;  // Optional user note (budget, priorities, etc.)
}
