package com.example.doan.controller;

import com.example.doan.entity.Brand;
import com.example.doan.entity.Category;
import com.example.doan.entity.Laptop;
import com.example.doan.repository.BrandRepository;
import com.example.doan.repository.CategoryRepository;
import com.example.doan.repository.LaptopRepository;
import com.example.doan.response.ApiResponse;
import com.example.doan.service.SearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/categories")
@RequiredArgsConstructor
public class CategoryBrandController {

    private final LaptopRepository laptopRepository;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;
    private final SearchService searchService;

    @GetMapping("/summary")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSummary() {
        List<Laptop> active = laptopRepository.findByDeleted(false);
        List<Category> allCategories = new ArrayList<>(categoryRepository.findAll());
        List<Brand> allBrands = new ArrayList<>(brandRepository.findAll());

        Map<String, Category> categoryByLowerName = new LinkedHashMap<>();
        for (Category c : allCategories) {
            if (c.getName() != null) {
                categoryByLowerName.put(c.getName().trim().toLowerCase(Locale.ROOT), c);
            }
        }

        Map<String, Brand> brandByLowerName = new LinkedHashMap<>();
        for (Brand b : allBrands) {
            if (b.getName() != null) {
                brandByLowerName.put(b.getName().trim().toLowerCase(Locale.ROOT), b);
            }
        }

        // Auto-seed any unlinked categories & brands from active laptops using in-memory lookup maps
        for (Laptop l : active) {
            boolean dirty = false;
            if (l.getCategory() != null && !l.getCategory().isBlank()) {
                String catName = l.getCategory().trim();
                String catKey = catName.toLowerCase(Locale.ROOT);
                Category cat = categoryByLowerName.get(catKey);
                if (cat == null) {
                    cat = categoryRepository.save(Category.builder().name(catName).build());
                    categoryByLowerName.put(catKey, cat);
                    allCategories.add(cat);
                }
                if (!cat.getCategoryId().equals(l.getCategoryId())) {
                    l.setCategoryId(cat.getCategoryId());
                    dirty = true;
                }
            }
            if (l.getBrand() != null && !l.getBrand().isBlank()) {
                String brandName = l.getBrand().trim();
                String brandKey = brandName.toLowerCase(Locale.ROOT);
                Brand br = brandByLowerName.get(brandKey);
                if (br == null) {
                    br = brandRepository.save(Brand.builder().name(brandName).build());
                    brandByLowerName.put(brandKey, br);
                    allBrands.add(br);
                }
                if (!br.getBrandId().equals(l.getBrandId())) {
                    l.setBrandId(br.getBrandId());
                    dirty = true;
                }
            }
            if (dirty) {
                laptopRepository.save(l);
            }
        }

        Map<String, Long> categoryCounts = active.stream()
                .filter(l -> l.getCategory() != null && !l.getCategory().isBlank())
                .collect(Collectors.groupingBy(l -> l.getCategory().trim().toLowerCase(Locale.ROOT), Collectors.counting()));

        Map<String, Long> brandCounts = active.stream()
                .filter(l -> l.getBrand() != null && !l.getBrand().isBlank())
                .collect(Collectors.groupingBy(l -> l.getBrand().trim().toLowerCase(Locale.ROOT), Collectors.counting()));

        List<Map<String, Object>> categories = allCategories.stream()
                .sorted(Comparator.comparing(Category::getName, String.CASE_INSENSITIVE_ORDER))
                .map(c -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", c.getCategoryId());
                    m.put("name", c.getName());
                    m.put("description", c.getDescription() != null ? c.getDescription() : "");
                    m.put("count", categoryCounts.getOrDefault(c.getName().trim().toLowerCase(Locale.ROOT), 0L));
                    return m;
                })
                .collect(Collectors.toList());

        List<Map<String, Object>> brands = allBrands.stream()
                .sorted(Comparator.comparing(Brand::getName, String.CASE_INSENSITIVE_ORDER))
                .map(b -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", b.getBrandId());
                    m.put("name", b.getName());
                    m.put("description", b.getDescription() != null ? b.getDescription() : "");
                    m.put("count", brandCounts.getOrDefault(b.getName().trim().toLowerCase(Locale.ROOT), 0L));
                    return m;
                })
                .collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.<Map<String, Object>>builder()
                .timestamp(LocalDateTime.now())
                .status(HttpStatus.OK.value())
                .message("Get category and brand summary success")
                .data(Map.of("categories", categories, "brands", brands))
                .build());
    }

    @PostMapping
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody Map<String, String> body) {
        String type = body.get("type");
        String name = body.get("name");
        String description = body.getOrDefault("description", "");

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Tên danh mục/thương hiệu không được để trống.");
        }
        String cleanName = name.trim();

        if ("brand".equalsIgnoreCase(type)) {
            if (brandRepository.existsByNameIgnoreCase(cleanName)) {
                throw new IllegalArgumentException("Thương hiệu '" + cleanName + "' đã tồn tại.");
            }
            Brand saved = brandRepository.save(Brand.builder().name(cleanName).description(description).build());
            return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.<Map<String, Object>>builder()
                    .timestamp(LocalDateTime.now())
                    .status(HttpStatus.CREATED.value())
                    .message("Thêm thương hiệu thành công.")
                    .data(Map.of("id", saved.getBrandId(), "name", saved.getName(), "description", saved.getDescription() != null ? saved.getDescription() : ""))
                    .build());
        } else {
            if (categoryRepository.existsByNameIgnoreCase(cleanName)) {
                throw new IllegalArgumentException("Danh mục '" + cleanName + "' đã tồn tại.");
            }
            Category saved = categoryRepository.save(Category.builder().name(cleanName).description(description).build());
            return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.<Map<String, Object>>builder()
                    .timestamp(LocalDateTime.now())
                    .status(HttpStatus.CREATED.value())
                    .message("Thêm danh mục thành công.")
                    .data(Map.of("id", saved.getCategoryId(), "name", saved.getName(), "description", saved.getDescription() != null ? saved.getDescription() : ""))
                    .build());
        }
    }

    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(
            @PathVariable Long id,
            @RequestBody Map<String, String> body
    ) {
        String type = body.get("type");
        String newName = body.get("name");
        String description = body.getOrDefault("description", "");

        if (newName == null || newName.isBlank()) {
            throw new IllegalArgumentException("Tên mới không được để trống.");
        }
        String cleanNewName = newName.trim();

        if ("brand".equalsIgnoreCase(type)) {
            Brand brand = brandRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thương hiệu."));
            String oldName = brand.getName();
            if (!oldName.equalsIgnoreCase(cleanNewName) && brandRepository.existsByNameIgnoreCase(cleanNewName)) {
                throw new IllegalArgumentException("Thương hiệu '" + cleanNewName + "' đã tồn tại.");
            }
            brand.setName(cleanNewName);
            brand.setDescription(description);
            brandRepository.save(brand);

            for (Laptop l : laptopRepository.findByDeleted(false)) {
                if (l.getBrand() != null && l.getBrand().trim().equalsIgnoreCase(oldName.trim())) {
                    l.setBrand(cleanNewName);
                    laptopRepository.save(l);
                    searchService.indexProduct(l);
                }
            }

            return ResponseEntity.ok(ApiResponse.<Map<String, Object>>builder()
                    .timestamp(LocalDateTime.now())
                    .status(HttpStatus.OK.value())
                    .message("Cập nhật thương hiệu thành công.")
                    .data(Map.of("id", brand.getBrandId(), "name", brand.getName(), "description", brand.getDescription() != null ? brand.getDescription() : ""))
                    .build());
        } else {
            Category category = categoryRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy danh mục."));
            String oldName = category.getName();
            if (!oldName.equalsIgnoreCase(cleanNewName) && categoryRepository.existsByNameIgnoreCase(cleanNewName)) {
                throw new IllegalArgumentException("Danh mục '" + cleanNewName + "' đã tồn tại.");
            }
            category.setName(cleanNewName);
            category.setDescription(description);
            categoryRepository.save(category);

            for (Laptop l : laptopRepository.findByDeleted(false)) {
                if (l.getCategory() != null && l.getCategory().trim().equalsIgnoreCase(oldName.trim())) {
                    l.setCategory(cleanNewName);
                    laptopRepository.save(l);
                    searchService.indexProduct(l);
                }
            }

            return ResponseEntity.ok(ApiResponse.<Map<String, Object>>builder()
                    .timestamp(LocalDateTime.now())
                    .status(HttpStatus.OK.value())
                    .message("Cập nhật danh mục thành công.")
                    .data(Map.of("id", category.getCategoryId(), "name", category.getName(), "description", category.getDescription() != null ? category.getDescription() : ""))
                    .build());
        }
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> delete(
            @PathVariable Long id,
            @RequestParam(defaultValue = "category") String type
    ) {
        List<Laptop> active = laptopRepository.findByDeleted(false);
        if ("brand".equalsIgnoreCase(type)) {
            Brand brand = brandRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thương hiệu."));
            long count = active.stream()
                    .filter(l -> l.getBrand() != null && l.getBrand().trim().equalsIgnoreCase(brand.getName().trim()))
                    .count();
            if (count > 0) {
                throw new IllegalArgumentException("Không thể xóa thương hiệu '" + brand.getName() + "' vì vẫn còn " + count + " sản phẩm đang kinh doanh. Hãy chuyển nhóm trước.");
            }
            brandRepository.delete(brand);
            return ResponseEntity.ok(ApiResponse.<Void>builder()
                    .timestamp(LocalDateTime.now())
                    .status(HttpStatus.OK.value())
                    .message("Đã xóa thương hiệu '" + brand.getName() + "'.")
                    .build());
        } else {
            Category category = categoryRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy danh mục."));
            long count = active.stream()
                    .filter(l -> l.getCategory() != null && l.getCategory().trim().equalsIgnoreCase(category.getName().trim()))
                    .count();
            if (count > 0) {
                throw new IllegalArgumentException("Không thể xóa danh mục '" + category.getName() + "' vì vẫn còn " + count + " sản phẩm đang kinh doanh. Hãy chuyển nhóm trước.");
            }
            categoryRepository.delete(category);
            return ResponseEntity.ok(ApiResponse.<Void>builder()
                    .timestamp(LocalDateTime.now())
                    .status(HttpStatus.OK.value())
                    .message("Đã xóa danh mục '" + category.getName() + "'.")
                    .build());
        }
    }

    @PostMapping("/rename")
    @Transactional
    public ResponseEntity<ApiResponse<Integer>> rename(@RequestBody Map<String, String> body) {
        String type = body.get("type");
        String oldName = body.get("oldName");
        String newName = body.get("newName");

        if (oldName == null || oldName.isBlank() || newName == null || newName.isBlank()) {
            throw new IllegalArgumentException("Tên cũ và tên mới không được để trống.");
        }

        if ("brand".equalsIgnoreCase(type)) {
            brandRepository.findByNameIgnoreCase(oldName.trim()).ifPresent(b -> {
                b.setName(newName.trim());
                brandRepository.save(b);
            });
        } else {
            categoryRepository.findByNameIgnoreCase(oldName.trim()).ifPresent(c -> {
                c.setName(newName.trim());
                categoryRepository.save(c);
            });
        }

        List<Laptop> active = laptopRepository.findByDeleted(false);
        int updatedCount = 0;
        for (Laptop laptop : active) {
            if ("brand".equalsIgnoreCase(type)) {
                if (laptop.getBrand() != null && laptop.getBrand().trim().equalsIgnoreCase(oldName.trim())) {
                    laptop.setBrand(newName.trim());
                    laptopRepository.save(laptop);
                    searchService.indexProduct(laptop);
                    updatedCount++;
                }
            } else {
                if (laptop.getCategory() != null && laptop.getCategory().trim().equalsIgnoreCase(oldName.trim())) {
                    laptop.setCategory(newName.trim());
                    laptopRepository.save(laptop);
                    searchService.indexProduct(laptop);
                    updatedCount++;
                }
            }
        }

        return ResponseEntity.ok(ApiResponse.<Integer>builder()
                .timestamp(LocalDateTime.now())
                .status(HttpStatus.OK.value())
                .message("Đã cập nhật " + updatedCount + " sản phẩm.")
                .data(updatedCount)
                .build());
    }

    @PostMapping("/reassign")
    @Transactional
    public ResponseEntity<ApiResponse<Integer>> reassign(@RequestBody Map<String, String> body) {
        String type = body.get("type");
        String fromName = body.get("fromName");
        String toName = body.get("toName");

        if (fromName == null || fromName.isBlank()) {
            throw new IllegalArgumentException("Tên phân loại nguồn không được để trống.");
        }
        if (toName == null || toName.isBlank()) {
            throw new IllegalArgumentException("Không thể xóa hoặc bỏ trống phân loại của các sản phẩm đang kinh doanh nếu chưa chọn danh mục/thương hiệu thay thế.");
        }

        List<Laptop> active = laptopRepository.findByDeleted(false);
        int updatedCount = 0;
        for (Laptop laptop : active) {
            if ("brand".equalsIgnoreCase(type)) {
                if (laptop.getBrand() != null && laptop.getBrand().trim().equalsIgnoreCase(fromName.trim())) {
                    laptop.setBrand(toName.trim());
                    laptopRepository.save(laptop);
                    searchService.indexProduct(laptop);
                    updatedCount++;
                }
            } else {
                if (laptop.getCategory() != null && laptop.getCategory().trim().equalsIgnoreCase(fromName.trim())) {
                    laptop.setCategory(toName.trim());
                    laptopRepository.save(laptop);
                    searchService.indexProduct(laptop);
                    updatedCount++;
                }
            }
        }

        return ResponseEntity.ok(ApiResponse.<Integer>builder()
                .timestamp(LocalDateTime.now())
                .status(HttpStatus.OK.value())
                .message("Đã chuyển " + updatedCount + " sản phẩm sang " + toName.trim())
                .data(updatedCount)
                .build());
    }
}
