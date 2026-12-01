package com.example.doan.service;

import com.example.doan.dto.CompareAdviceRequest;
import com.example.doan.dto.CompareAdviceResponse;
import com.example.doan.entity.Laptop;
import com.example.doan.repository.LaptopRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.text.NumberFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiCompareService {

    private final LaptopRepository laptopRepository;
    private final ObjectMapper objectMapper;

    @Value("${ai.gemini.api-key:}")
    private String geminiApiKey;

    @Value("${ai.gemini.model:gemini-2.5-flash}")
    private String geminiModel;

    private final RestTemplate restTemplate = new RestTemplate();

    public CompareAdviceResponse generateComparisonAdvice(CompareAdviceRequest request) {
        if (request == null || request.getProductIds() == null || request.getProductIds().size() < 2) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất 2 sản phẩm để AI phân tích và so sánh.");
        }

        List<Laptop> laptops = new ArrayList<>();
        for (Long id : request.getProductIds()) {
            laptopRepository.findById(id).ifPresent(laptops::add);
        }

        if (laptops.size() < 2) {
            throw new IllegalArgumentException("Không tìm thấy đủ 2 sản phẩm hợp lệ để so sánh.");
        }

        String usageNeed = (request.getUsageNeed() == null || request.getUsageNeed().isBlank())
                ? "general"
                : request.getUsageNeed().trim().toLowerCase();
        String customPrompt = request.getCustomPrompt() == null ? "" : request.getCustomPrompt().trim();

        // Ưu tiên gọi Google Gemini API nếu đã cấu hình GEMINI_API_KEY
        if (geminiApiKey != null && !geminiApiKey.isBlank()) {
            try {
                CompareAdviceResponse geminiResponse = callGeminiApi(laptops, usageNeed, customPrompt);
                if (geminiResponse != null) {
                    return geminiResponse;
                }
            } catch (Exception e) {
                log.warn("Không thể gọi Gemini API ({}), tự động chuyển sang bộ phân tích thông minh nội bộ.", e.getMessage());
            }
        }

        return buildSmartFallbackAdvice(laptops, usageNeed, customPrompt);
    }

    private CompareAdviceResponse callGeminiApi(List<Laptop> laptops, String usageNeed, String customPrompt) throws Exception {
        String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                + geminiModel + ":generateContent?key=" + geminiApiKey.trim();

        String prompt = buildPromptForGemini(laptops, usageNeed, customPrompt);

        Map<String, Object> body = Map.of(
                "contents", List.of(
                        Map.of("parts", List.of(Map.of("text", prompt)))
                ),
                "generationConfig", Map.of(
                        "temperature", 0.4,
                        "responseMimeType", "application/json"
                )
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<String> response = restTemplate.postForEntity(url, new HttpEntity<>(body, headers), String.class);
        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            return null;
        }

        JsonNode root = objectMapper.readTree(response.getBody());
        JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
        if (textNode.isMissingNode() || textNode.asText().isBlank()) {
            return null;
        }

        String jsonText = textNode.asText().trim();
        if (jsonText.startsWith("```")) {
            jsonText = jsonText.replaceAll("^```(?:json)?\\s*", "").replaceAll("\\s*```$", "");
        }

        CompareAdviceResponse parsed = objectMapper.readValue(jsonText, CompareAdviceResponse.class);
        parsed.setSource("GEMINI_AI");
        return parsed;
    }

    private String buildPromptForGemini(List<Laptop> laptops, String usageNeed, String customPrompt) {
        String needLabel = switch (usageNeed) {
            case "office" -> "Văn phòng & Học tập (ưu tiên độ bền, pin lâu, gõ thoải mái, giá hợp lý)";
            case "gaming" -> "Gaming & Esports (ưu tiên GPU rời mạnh, CPU hiệu năng cao, màn hình tần số quét cao, tản nhiệt tốt)";
            case "design" -> "Đồ họa / Edit Video / AI (ưu tiên GPU mạnh, RAM lớn, màn hình độ phân giải cao & chuẩn màu, NPU/AI)";
            case "portable" -> "Di chuyển nhiều / Mỏng nhẹ (ưu tiên trọng lượng nhẹ, pin lâu, thiết kế gọn)";
            default -> "Tổng quan & Cân bằng hiệu năng / giá thành";
        };

        StringBuilder sb = new StringBuilder();
        sb.append("Bạn là chuyên gia tư vấn mua laptop tại NEXUS Tech. Hãy so sánh các laptop sau bằng tiếng Việt ngắn gọn, rõ ràng, thực tế, giúp khách hàng dễ chốt mua.\n");
        sb.append("Nhu cầu chính của khách hàng: ").append(needLabel).append("\n");
        if (!customPrompt.isBlank()) {
            sb.append("Yêu cầu bổ sung của khách hàng: ").append(customPrompt).append("\n");
        }
        sb.append("\nDanh sách laptop đang so sánh:\n");

        for (Laptop l : laptops) {
            sb.append("- productId: ").append(l.getProductId())
                    .append(" | Tên: ").append(safe(l.getName()))
                    .append(" | Hãng: ").append(safe(l.getBrand()))
                    .append(" | Giá: ").append(formatVnd(l.getPrice()))
                    .append(" | CPU: ").append(safe(l.getCpuTechnology()))
                    .append(" (").append(safe(l.getCpuCores())).append(" nhân)")
                    .append(" | NPU/AI: ").append(safe(l.getNpu()))
                    .append(" | GPU: ").append(safe(l.getGpuCard()))
                    .append(" | RAM: ").append(safe(l.getRam())).append(" (Max: ").append(safe(l.getMaxRam())).append(")")
                    .append(" | SSD: ").append(safe(l.getStorage()))
                    .append(" | Màn hình: ").append(safe(l.getScreenSize())).append(" ")
                    .append(safe(l.getScreenResolution())).append(" ").append(safe(l.getPanel()))
                    .append(" ").append(safe(l.getRefreshRate())).append(" ").append(safe(l.getColorGamut()))
                    .append(" | Pin: ").append(safe(l.getBattery()))
                    .append(" | Trọng lượng: ").append(safe(l.getDimensionsWeight()))
                    .append("\n");
        }

        sb.append("\nHãy trả về JSON ĐÚNG cấu trúc sau (không thêm markdown hay giải thích ngoài JSON):\n");
        sb.append("{\n");
        sb.append("  \"recommendedProductId\": <Long id sản phẩm đáng mua nhất>,\n");
        sb.append("  \"recommendedProductName\": \"<Tên sản phẩm đáng mua nhất>\",\n");
        sb.append("  \"summary\": \"<Tóm tắt 2-3 câu so sánh trực diện điểm khác biệt lớn nhất giữa 2 máy>\",\n");
        sb.append("  \"verdict\": \"<Lời khuyên chốt mua 1-2 câu theo đúng nhu cầu khách hàng>\",\n");
        sb.append("  \"insights\": [\n");
        sb.append("    {\n");
        sb.append("      \"productId\": <Long>,\n");
        sb.append("      \"productName\": \"<Tên>\",\n");
        sb.append("      \"score\": <Số nguyên 60-99 đánh giá mức độ phù hợp>,\n");
        sb.append("      \"pros\": [\"<Ưu điểm 1>\", \"<Ưu điểm 2>\", \"<Ưu điểm 3>\"],\n");
        sb.append("      \"cons\": [\"<Hạn chế 1>\", \"<Hạn chế 2>\"],\n");
        sb.append("      \"bestFor\": \"<1 câu mô tả máy này hợp nhất với ai>\"\n");
        sb.append("    }\n");
        sb.append("  ]\n");
        sb.append("}\n");
        return sb.toString();
    }

    private CompareAdviceResponse buildSmartFallbackAdvice(List<Laptop> laptops, String usageNeed, String customPrompt) {
        String lowerCustom = customPrompt.toLowerCase();
        String effectiveNeed = usageNeed;
        if ("general".equals(effectiveNeed) && !lowerCustom.isBlank()) {
            if (lowerCustom.contains("game") || lowerCustom.contains("gaming") || lowerCustom.contains("chơi")) {
                effectiveNeed = "gaming";
            } else if (lowerCustom.contains("đồ họa") || lowerCustom.contains("video") || lowerCustom.contains("render") || lowerCustom.contains("ai")) {
                effectiveNeed = "design";
            } else if (lowerCustom.contains("nhẹ") || lowerCustom.contains("pin") || lowerCustom.contains("mang")) {
                effectiveNeed = "portable";
            } else if (lowerCustom.contains("văn phòng") || lowerCustom.contains("học") || lowerCustom.contains("rẻ") || lowerCustom.contains("sinh viên")) {
                effectiveNeed = "office";
            }
        }

        double minPrice = laptops.stream()
                .map(Laptop::getPrice)
                .filter(Objects::nonNull)
                .filter(p -> p > 0)
                .min(Double::compareTo)
                .orElse(0.0);

        List<CompareAdviceResponse.ProductInsight> insights = new ArrayList<>();
        Laptop bestLaptop = laptops.get(0);
        int bestScore = -1;

        for (Laptop l : laptops) {
            int cpuScore = evaluateCpu(l);
            int gpuScore = evaluateGpu(l);
            int ramScore = evaluateRam(l);
            int storageScore = evaluateStorage(l);
            int screenScore = evaluateScreen(l);
            int portabilityScore = evaluatePortability(l);
            int valueScore = evaluateValue(l, minPrice);

            double weighted = switch (effectiveNeed) {
                case "gaming" -> gpuScore * 0.35 + cpuScore * 0.25 + screenScore * 0.20 + ramScore * 0.12 + valueScore * 0.08;
                case "design" -> gpuScore * 0.28 + cpuScore * 0.25 + screenScore * 0.22 + ramScore * 0.17 + storageScore * 0.08;
                case "portable" -> portabilityScore * 0.38 + cpuScore * 0.20 + screenScore * 0.17 + ramScore * 0.12 + valueScore * 0.13;
                case "office" -> valueScore * 0.30 + portabilityScore * 0.25 + cpuScore * 0.20 + ramScore * 0.15 + storageScore * 0.10;
                default -> cpuScore * 0.24 + gpuScore * 0.20 + ramScore * 0.16 + screenScore * 0.15 + portabilityScore * 0.10 + valueScore * 0.15;
            };

            int finalScore = Math.max(62, Math.min(98, (int) Math.round(weighted)));
            if (finalScore > bestScore) {
                bestScore = finalScore;
                bestLaptop = l;
            }

            List<String> pros = new ArrayList<>();
            List<String> cons = new ArrayList<>();

            if (gpuScore >= 82) {
                pros.add("Card đồ họa rời mạnh (" + safe(l.getGpuCard()) + "), xử lý tốt game nặng và đồ họa.");
            } else if (gpuScore <= 65) {
                cons.add("Đồ họa tích hợp (" + safe(l.getGpuCard()) + "), không chuyên cho game AAA hoặc render 3D nặng.");
            }

            if (cpuScore >= 82) {
                pros.add("Vi xử lý hiệu năng cao (" + safe(l.getCpuTechnology()) + "), đa nhiệm mượt mà.");
            }

            int ramGb = extractFirstInt(l.getRam(), 16);
            if (ramGb >= 24) {
                pros.add("Dung lượng RAM lớn (" + safe(l.getRam()) + "), thoải mái chạy nhiều tác vụ nặng.");
            } else if (ramGb <= 8) {
                cons.add("RAM cơ bản (" + safe(l.getRam()) + "), nên cân nhắc nâng cấp nếu mở nhiều ứng dụng.");
            } else {
                pros.add("RAM " + safe(l.getRam()) + " đáp ứng tốt đa số nhu cầu học tập và làm việc.");
            }

            if (screenScore >= 82) {
                pros.add("Màn hình chất lượng cao (" + safe(l.getScreenResolution()) + " " + safe(l.getRefreshRate()) + ").");
            }

            if (l.getPrice() != null && minPrice > 0 && l.getPrice() <= minPrice) {
                pros.add("Mức giá dễ tiếp cận hơn (" + formatVnd(l.getPrice()) + ").");
            } else if (l.getPrice() != null && minPrice > 0 && l.getPrice() > minPrice * 1.15) {
                cons.add("Chi phí đầu tư cao hơn (" + formatVnd(l.getPrice()) + ") so với mẫu còn lại.");
            }

            double weightKg = extractWeightKg(l.getDimensionsWeight());
            if (weightKg > 0 && weightKg <= 1.55) {
                pros.add("Thiết kế gọn nhẹ (~" + weightKg + " kg), thuận tiện mang theo hằng ngày.");
            } else if (weightKg >= 2.2) {
                cons.add("Trọng lượng tương đối nặng (~" + weightKg + " kg), ít linh hoạt khi di chuyển liên tục.");
            }

            if (pros.isEmpty()) {
                pros.add("Cấu hình cân bằng trong tầm giá " + formatVnd(l.getPrice()) + ".");
            }
            if (cons.isEmpty()) {
                cons.add("Cần cân nhắc giữa nhu cầu thực tế và ngân sách để tối ưu chi phí.");
            }

            String bestFor;
            if (gpuScore >= 82 && screenScore >= 80) {
                bestFor = "Game thủ, designer, editor video hoặc kỹ sư cần hiệu năng CPU/GPU mạnh.";
            } else if (weightKg > 0 && weightKg <= 1.55) {
                bestFor = "Sinh viên, nhân viên văn phòng và người hay di chuyển cần máy mỏng nhẹ.";
            } else if (l.getPrice() != null && minPrice > 0 && l.getPrice() <= minPrice) {
                bestFor = "Người dùng muốn tối ưu ngân sách nhưng vẫn đảm bảo hiệu năng ổn định.";
            } else {
                bestFor = "Người dùng làm việc đa nhiệm, học tập và giải trí cân bằng hằng ngày.";
            }

            insights.add(CompareAdviceResponse.ProductInsight.builder()
                    .productId(l.getProductId())
                    .productName(l.getName())
                    .score(finalScore)
                    .pros(pros.subList(0, Math.min(3, pros.size())))
                    .cons(cons.subList(0, Math.min(2, cons.size())))
                    .bestFor(bestFor)
                    .build());
        }

        Laptop first = laptops.get(0);
        Laptop second = laptops.get(1);
        String priceDiffText = "";
        if (first.getPrice() != null && second.getPrice() != null && !first.getPrice().equals(second.getPrice())) {
            double diff = Math.abs(first.getPrice() - second.getPrice());
            Laptop cheaper = first.getPrice() < second.getPrice() ? first : second;
            priceDiffText = " Mức giá chênh lệch " + formatVnd(diff) + ", trong đó " + cheaper.getName() + " tiết kiệm hơn.";
        }

        String needSummary = switch (effectiveNeed) {
            case "gaming" -> "nhu cầu Gaming & Esports";
            case "design" -> "nhu cầu Đồ họa / Edit Video / AI";
            case "portable" -> "nhu cầu Mỏng nhẹ & Di chuyển";
            case "office" -> "nhu cầu Văn phòng & Học tập";
            default -> "nhu cầu sử dụng tổng quan & cân bằng";
        };

        String summary = "Dựa trên đối chiếu thông số CPU, GPU, RAM, màn hình và giá bán giữa "
                + first.getName() + " và " + second.getName() + ", cả hai đều có thế mạnh riêng." + priceDiffText;

        String verdict = "Với " + needSummary
                + (!customPrompt.isBlank() ? " (kèm yêu cầu: \"" + customPrompt + "\")" : "")
                + ", " + bestLaptop.getName() + " là lựa chọn nổi bật hơn với điểm đánh giá " + bestScore + "/100.";

        return CompareAdviceResponse.builder()
                .recommendedProductId(bestLaptop.getProductId())
                .recommendedProductName(bestLaptop.getName())
                .summary(summary)
                .verdict(verdict)
                .source("SMART_ENGINE")
                .insights(insights)
                .build();
    }

    private int evaluateCpu(Laptop l) {
        String cpu = safe(l.getCpuTechnology()).toLowerCase();
        int score = 70;
        if (cpu.contains("i9") || cpu.contains("ultra 9") || cpu.contains("ryzen 9") || cpu.contains("m4 max") || cpu.contains("m3 max")) score = 95;
        else if (cpu.contains("i7") || cpu.contains("ultra 7") || cpu.contains("ryzen 7") || cpu.contains("m4 pro") || cpu.contains("m3 pro")) score = 87;
        else if (cpu.contains("i5") || cpu.contains("ultra 5") || cpu.contains("ryzen 5") || cpu.contains("m4") || cpu.contains("m3") || cpu.contains("m2")) score = 78;
        if (safe(l.getNpu()).length() > 2 && !safe(l.getNpu()).equals("-")) score = Math.min(98, score + 4);
        return score;
    }

    private int evaluateGpu(Laptop l) {
        String gpu = safe(l.getGpuCard()).toLowerCase();
        if (gpu.contains("rtx 50") || gpu.contains("rtx 4090") || gpu.contains("rtx 4080") || gpu.contains("rtx 4070")) return 96;
        if (gpu.contains("rtx 4060") || gpu.contains("rtx 4050") || gpu.contains("rtx 3070") || gpu.contains("rtx 3060")) return 88;
        if (gpu.contains("rtx 3050") || gpu.contains("rtx 2050") || gpu.contains("gtx") || gpu.contains("radeon rx")) return 80;
        if (gpu.contains("arc") || gpu.contains("radeon 780m") || gpu.contains("radeon 890m") || gpu.contains("apple")) return 73;
        return 62;
    }

    private int evaluateRam(Laptop l) {
        int gb = extractFirstInt(l.getRam(), 16);
        if (gb >= 32) return 95;
        if (gb >= 24) return 88;
        if (gb >= 16) return 80;
        return 65;
    }

    private int evaluateStorage(Laptop l) {
        String s = safe(l.getStorage()).toLowerCase();
        if (s.contains("2 tb") || s.contains("2tb")) return 95;
        if (s.contains("1 tb") || s.contains("1tb")) return 88;
        if (s.contains("512")) return 78;
        return 68;
    }

    private int evaluateScreen(Laptop l) {
        String res = safe(l.getScreenResolution()).toLowerCase();
        String panel = safe(l.getPanel()).toLowerCase();
        int hz = extractFirstInt(l.getRefreshRate(), 60);
        int score = 72;
        if (res.contains("4k") || res.contains("3840") || res.contains("3.2k") || res.contains("2.8k") || res.contains("2560") || res.contains("qhd")) score += 10;
        if (panel.contains("oled") || panel.contains("mini led") || panel.contains("retina")) score += 8;
        if (hz >= 144) score += 8;
        else if (hz >= 120) score += 5;
        return Math.min(98, score);
    }

    private int evaluatePortability(Laptop l) {
        double kg = extractWeightKg(l.getDimensionsWeight());
        int wh = extractFirstInt(l.getBattery(), 55);
        int score = 74;
        if (kg > 0) {
            if (kg <= 1.35) score += 16;
            else if (kg <= 1.65) score += 10;
            else if (kg >= 2.3) score -= 12;
        }
        if (wh >= 75) score += 8;
        else if (wh >= 60) score += 4;
        return Math.max(55, Math.min(96, score));
    }

    private int evaluateValue(Laptop l, double minPrice) {
        if (l.getPrice() == null || l.getPrice() <= 0 || minPrice <= 0) return 75;
        double ratio = minPrice / l.getPrice();
        return Math.max(60, Math.min(95, (int) Math.round(65 + ratio * 30)));
    }

    private int extractFirstInt(String text, int fallback) {
        if (text == null) return fallback;
        Matcher m = Pattern.compile("(\\d+)").matcher(text);
        return m.find() ? Integer.parseInt(m.group(1)) : fallback;
    }

    private double extractWeightKg(String text) {
        if (text == null) return -1;
        Matcher m = Pattern.compile("(\\d+[.,]\\d+)\\s*kg", Pattern.CASE_INSENSITIVE).matcher(text);
        if (m.find()) {
            return Double.parseDouble(m.group(1).replace(',', '.'));
        }
        return -1;
    }

    private String safe(String val) {
        return (val == null || val.isBlank()) ? "-" : val.trim();
    }

    private String formatVnd(Double price) {
        if (price == null) return "Liên hệ";
        NumberFormat nf = NumberFormat.getInstance(new Locale("vi", "VN"));
        return nf.format(price.longValue()) + " ₫";
    }
}
