package com.example.doan.service;

import com.example.doan.dto.LaptopExcelRequest;
import com.example.doan.dto.LaptopRequest;
import com.example.doan.entity.Brand;
import com.example.doan.entity.Category;
import com.example.doan.entity.Laptop;
import com.example.doan.repository.BrandRepository;
import com.example.doan.repository.CategoryRepository;
import com.example.doan.repository.LaptopRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductNormalizationTest {

    @Mock
    private LaptopRepository laptopRepository;
    @Mock
    private ExcelProductService excelProductService;
    @Mock
    private CloudinaryService cloudinaryService;
    @Mock
    private SearchService searchService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private BrandRepository brandRepository;
    @Mock
    private CategoryRepository categoryRepository;

    @InjectMocks
    private ProductService productService;

    @Test
    void transientBrandAndCategoryReflectRelatedEntities() {
        Laptop laptop = new Laptop();
        assertNull(laptop.getBrand());
        assertNull(laptop.getCategory());

        laptop.setBrandEntity(Brand.builder().brandId(3L).name("ASUS").build());
        laptop.setCategoryEntity(Category.builder().categoryId(2L).name("Laptop Gaming").build());

        assertEquals("ASUS", laptop.getBrand());
        assertEquals("Laptop Gaming", laptop.getCategory());
    }

    @Test
    void createLaptopResolvesAndAssignsBrandAndCategoryForeignKeys() {
        LaptopRequest req = new LaptopRequest();
        req.setName("ASUS ROG Strix G16");
        req.setPrice("35000000");
        req.setBrand("ASUS");
        req.setCategory("Laptop Gaming");

        Brand asus = Brand.builder().brandId(2L).name("ASUS").build();
        Category gaming = Category.builder().categoryId(2L).name("Laptop Gaming").build();

        when(laptopRepository.findByLink(any())).thenReturn(Optional.empty());
        when(brandRepository.findByNameIgnoreCase("ASUS")).thenReturn(Optional.of(asus));
        when(categoryRepository.findByNameIgnoreCase("Laptop Gaming")).thenReturn(Optional.of(gaming));
        when(laptopRepository.save(any(Laptop.class))).thenAnswer(inv -> inv.getArgument(0));

        Laptop saved = productService.createLaptop(req);

        assertEquals(2L, saved.getBrandId());
        assertEquals(2L, saved.getCategoryId());
        assertEquals("ASUS", saved.getBrand());
        assertEquals("Laptop Gaming", saved.getCategory());
        verify(searchService).indexProduct(saved);
    }

    @Test
    void createManyLaptopsFromExcelPreloadsCachesAndCreatesMissingBrandOrCategory() {
        LaptopExcelRequest row = new LaptopExcelRequest();
        row.setName("Lenovo ThinkPad X1");
        row.setPrice("42000000");
        row.setBrand("Lenovo");
        row.setCategory("Laptop Doanh nhân");

        Brand lenovo = Brand.builder().brandId(4L).name("Lenovo").build();
        Category biz = Category.builder().categoryId(9L).name("Laptop Doanh nhân").build();

        when(brandRepository.findAll()).thenReturn(List.of(lenovo));
        when(categoryRepository.findAll()).thenReturn(List.of());
        when(categoryRepository.findByNameIgnoreCase("Laptop Doanh nhân")).thenReturn(Optional.empty());
        when(categoryRepository.save(any(Category.class))).thenReturn(biz);
        when(laptopRepository.findByLink(any())).thenReturn(Optional.empty());
        when(laptopRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<Laptop> saved = productService.createManyLaptopsFromExcel(List.of(row));

        assertEquals(1, saved.size());
        assertEquals(4L, saved.get(0).getBrandId());
        assertEquals("Lenovo", saved.get(0).getBrand());
        assertEquals(9L, saved.get(0).getCategoryId());
        assertEquals("Laptop Doanh nhân", saved.get(0).getCategory());
    }
}
