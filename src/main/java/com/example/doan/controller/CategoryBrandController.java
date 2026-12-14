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
import org.springframework.cache.annotation.CacheEvict;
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
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSummary() {
        List<Laptop> active = laptopRepository.findByDeleted(false);
        List<Category> allCategories = categoryRepository.findAll();
        List<Brand> allBrands = brandRepository.findAll();

        Map<Long, Long> categoryCounts = active.stream()
                .filter(l -> l.getCategoryId() != null)
                .collect(Collectors.groupingBy(Laptop::getCategoryId, Collectors.counting()));

        Map<Long, Long> brandCounts = active.stream()
                .filter(l -> l.getBrandId() != null)
                .collect(Collectors.groupingBy(Laptop::getBrandId, Collectors.counting()));

        List<Map<String, Object>> categories = allCategories.stream()
                .sorted(Comparator.comparing(Category::getName, String.CASE_INSENSITIVE_ORDER))
                .map(c -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", c.getCategoryId());
                    m.put("name", c.getName());
                    m.put("description", c.getDescription() != null ? c.getDescription() : "");
                    m.put("count", categoryCounts.getOrDefault(c.getCategoryId(), 0L));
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
                    m.put("count", brandCounts.getOrDefault(b.getBrandId(), 0L));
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
    @CacheEvict(value = {"laptops", "laptop"}, allEntries = true)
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
            Brand savedBrand = brandRepository.save(brand);

            for (Laptop l : laptopRepository.findByBrandIdAndDeletedFalse(id)) {
                l.setBrandEntity(savedBrand);
                searchService.indexProduct(l);
            }

            return ResponseEntity.ok(ApiResponse.<Map<String, Object>>builder()
                    .timestamp(LocalDateTime.now())
                    .status(HttpStatus.OK.value())
                    .message("Cập nhật thương hiệu thành công.")
                    .data(Map.of("id", savedBrand.getBrandId(), "name", savedBrand.getName(), "description", savedBrand.getDescription() != null ? savedBrand.getDescription() : ""))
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
            Category savedCategory = categoryRepository.save(category);

            for (Laptop l : laptopRepository.findByCategoryIdAndDeletedFalse(id)) {
                l.setCategoryEntity(savedCategory);
                searchService.indexProduct(l);
            }

            return ResponseEntity.ok(ApiResponse.<Map<String, Object>>builder()
                    .timestamp(LocalDateTime.now())
                    .status(HttpStatus.OK.value())
                    .message("Cập nhật danh mục thành công.")
                    .data(Map.of("id", savedCategory.getCategoryId(), "name", savedCategory.getName(), "description", savedCategory.getDescription() != null ? savedCategory.getDescription() : ""))
                    .build());
        }
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> delete(
            @PathVariable Long id,
            @RequestParam(defaultValue = "category") String type
    ) {
        if ("brand".equalsIgnoreCase(type)) {
            Brand brand = brandRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thương hiệu."));
            long count = laptopRepository.countByBrandId(id);
            if (count > 0) {
                throw new IllegalArgumentException("Không thể xóa thương hiệu '" + brand.getName() + "' vì vẫn còn " + count + " sản phẩm liên kết. Hãy chuyển nhóm trước.");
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
            long count = laptopRepository.countByCategoryId(id);
            if (count > 0) {
                throw new IllegalArgumentException("Không thể xóa danh mục '" + category.getName() + "' vì vẫn còn " + count + " sản phẩm liên kết. Hãy chuyển nhóm trước.");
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
    @CacheEvict(value = {"laptops", "laptop"}, allEntries = true)
    public ResponseEntity<ApiResponse<Integer>> rename(@RequestBody Map<String, String> body) {
        String type = body.get("type");
        String oldName = body.get("oldName");
        String newName = body.get("newName");

        if (oldName == null || oldName.isBlank() || newName == null || newName.isBlank()) {
            throw new IllegalArgumentException("Tên cũ và tên mới không được để trống.");
        }
        String cleanNewName = newName.trim();
        int updatedCount = 0;

        if ("brand".equalsIgnoreCase(type)) {
            Optional<Brand> brandOpt = brandRepository.findByNameIgnoreCase(oldName.trim());
            if (brandOpt.isPresent()) {
                Brand brand = brandOpt.get();
                brand.setName(cleanNewName);
                Brand savedBrand = brandRepository.save(brand);
                List<Laptop> affected = laptopRepository.findByBrandIdAndDeletedFalse(savedBrand.getBrandId());
                for (Laptop laptop : affected) {
                    laptop.setBrandEntity(savedBrand);
                    searchService.indexProduct(laptop);
                    updatedCount++;
                }
            }
        } else {
            Optional<Category> catOpt = categoryRepository.findByNameIgnoreCase(oldName.trim());
            if (catOpt.isPresent()) {
                Category category = catOpt.get();
                category.setName(cleanNewName);
                Category savedCat = categoryRepository.save(category);
                List<Laptop> affected = laptopRepository.findByCategoryIdAndDeletedFalse(savedCat.getCategoryId());
                for (Laptop laptop : affected) {
                    laptop.setCategoryEntity(savedCat);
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
    @CacheEvict(value = {"laptops", "laptop"}, allEntries = true)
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

        String cleanToName = toName.trim();
        int updatedCount = 0;

        if ("brand".equalsIgnoreCase(type)) {
            Optional<Brand> fromBrand = brandRepository.findByNameIgnoreCase(fromName.trim());
            if (fromBrand.isPresent()) {
                Brand toBrand = brandRepository.findByNameIgnoreCase(cleanToName)
                        .orElseGet(() -> brandRepository.save(Brand.builder().name(cleanToName).build()));
                for (Laptop laptop : laptopRepository.findByBrandIdAndDeletedFalse(fromBrand.get().getBrandId())) {
                    laptop.setBrandId(toBrand.getBrandId());
                    laptop.setBrandEntity(toBrand);
                    laptopRepository.save(laptop);
                    searchService.indexProduct(laptop);
                    updatedCount++;
                }
            }
        } else {
            Optional<Category> fromCat = categoryRepository.findByNameIgnoreCase(fromName.trim());
            if (fromCat.isPresent()) {
                Category toCat = categoryRepository.findByNameIgnoreCase(cleanToName)
                        .orElseGet(() -> categoryRepository.save(Category.builder().name(cleanToName).build()));
                for (Laptop laptop : laptopRepository.findByCategoryIdAndDeletedFalse(fromCat.get().getCategoryId())) {
                    laptop.setCategoryId(toCat.getCategoryId());
                    laptop.setCategoryEntity(toCat);
                    laptopRepository.save(laptop);
                    searchService.indexProduct(laptop);
                    updatedCount++;
                }
            }
        }

        return ResponseEntity.ok(ApiResponse.<Integer>builder()
                .timestamp(LocalDateTime.now())
                .status(HttpStatus.OK.value())
                .message("Đã chuyển " + updatedCount + " sản phẩm sang " + cleanToName)
                .data(updatedCount)
                .build());
    }
}
