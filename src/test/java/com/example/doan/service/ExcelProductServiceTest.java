package com.example.doan.service;

import com.example.doan.dto.LaptopExcelRequest;
import com.example.doan.response.ExcelResult;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ExcelProductServiceTest {

    private final ExcelProductService excelProductService = new ExcelProductService();

    private MockMultipartFile createWorkbookFile(Map<String, String> columns) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Laptops");
            Row header = sheet.createRow(0);
            Row data = sheet.createRow(1);
            int idx = 0;
            for (Map.Entry<String, String> entry : columns.entrySet()) {
                header.createCell(idx).setCellValue(entry.getKey());
                data.createCell(idx).setCellValue(entry.getValue());
                idx++;
            }
            workbook.write(out);
            return new MockMultipartFile(
                    "file",
                    "laptops.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    out.toByteArray()
            );
        }
    }

    @Test
    void importExcel_tgddHeaders_parsesCpuGpuBrandAndCategory() throws Exception {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("Tên sản phẩm", "Laptop Test Ultra 7");
        row.put("Bộ xử lý - Công nghệ CPU", "Intel Core Ultra 7 Meteor Lake - 155H");
        row.put("Bộ xử lý - Số nhân", "16");
        row.put("Bộ xử lý - Số luồng", "22");
        row.put("Bộ xử lý - Tốc độ CPU", "Turbo Boost 4.80 GHz");
        row.put("Bộ xử lý - NPU", "Intel AI Boost");
        row.put("Bộ xử lý - Hiệu năng xử lý AI (TOPS)", "Lên đến 11 TOPS");
        row.put("Đồ hoạ (GPU) - Card màn hình", "Card tích hợp - Intel Arc Graphics");
        row.put("Đồ hoạ (GPU) - Số nhân GPU", "8");
        row.put("Đồ hoạ (GPU) - Công suất đồ hoạ - TGP", "45 W");
        row.put("Đồ hoạ (GPU) - Hiệu năng xử lý AI (TOPS)", "15 TOPS");
        row.put("Thương hiệu", "Lenovo");
        row.put("Danh mục", "Ultrabook");

        ExcelResult<LaptopExcelRequest> result = excelProductService.importExcel(
                createWorkbookFile(row),
                LaptopExcelRequest.class
        );

        assertFalse(result.isHasError());
        assertEquals(1, result.getData().size());
        LaptopExcelRequest item = result.getData().get(0);
        assertEquals("Intel Core Ultra 7 Meteor Lake - 155H", item.getCpuTechnology());
        assertEquals("16", item.getCpuCores());
        assertEquals("22", item.getCpuThreads());
        assertEquals("Turbo Boost 4.80 GHz", item.getCpuSpeed());
        assertEquals("Intel AI Boost", item.getNpu());
        assertEquals("Lên đến 11 TOPS", item.getCpuAiPerformanceTops());
        assertEquals("Card tích hợp - Intel Arc Graphics", item.getGpuCard());
        assertEquals("8", item.getGpuCores());
        assertEquals("45 W", item.getGpuTgp());
        assertEquals("15 TOPS", item.getGpuAiPerformanceTops());
        assertEquals("Lenovo", item.getBrand());
        assertEquals("Ultrabook", item.getCategory());
    }

    @Test
    void importExcel_legacyAliasesAndToneNormalization_parsesFields() throws Exception {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("Tên sản phẩm", "Laptop Legacy Alias");
        row.put("CPU - Công nghệ CPU", "AMD Ryzen 7 8845HS");
        row.put("CPU - Số nhân", "8");
        row.put("CPU - Số luồng", "16");
        row.put("CPU - Tốc độ CPU", "3.8 GHz - 5.1 GHz");
        row.put("CPU - NPU", "AMD Ryzen AI");
        row.put("CPU - Hiệu năng xử lý AI (TOPS)", "16 TOPS");
        row.put("Đồ họa (GPU) - Card màn hình", "NVIDIA GeForce RTX 4060 8GB");
        row.put("GPU - Số nhân", "3072");
        row.put("GPU - TGP", "140 W");
        row.put("GPU - TOPS", "242 TOPS");
        row.put("Hãng", "ASUS");
        row.put("Phân loại", "Gaming");

        ExcelResult<LaptopExcelRequest> result = excelProductService.importExcel(
                createWorkbookFile(row),
                LaptopExcelRequest.class
        );

        assertFalse(result.isHasError());
        assertEquals(1, result.getData().size());
        LaptopExcelRequest item = result.getData().get(0);
        assertEquals("AMD Ryzen 7 8845HS", item.getCpuTechnology());
        assertEquals("8", item.getCpuCores());
        assertEquals("16", item.getCpuThreads());
        assertEquals("3.8 GHz - 5.1 GHz", item.getCpuSpeed());
        assertEquals("AMD Ryzen AI", item.getNpu());
        assertEquals("16 TOPS", item.getCpuAiPerformanceTops());
        assertEquals("NVIDIA GeForce RTX 4060 8GB", item.getGpuCard());
        assertEquals("3072", item.getGpuCores());
        assertEquals("140 W", item.getGpuTgp());
        assertEquals("242 TOPS", item.getGpuAiPerformanceTops());
        assertEquals("ASUS", item.getBrand());
        assertEquals("Gaming", item.getCategory());
    }

    @Test
    void importExcel_realDatasetFile_parsesCpuAndGpuColumns() throws Exception {
        Path datasetPath = Paths.get("..", "thegioididong_laptops1.xlsx");
        if (!Files.exists(datasetPath)) {
            return;
        }

        try (InputStream in = Files.newInputStream(datasetPath)) {
            MockMultipartFile file = new MockMultipartFile(
                    "file",
                    "thegioididong_laptops1.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    in
            );
            ExcelResult<LaptopExcelRequest> result = excelProductService.importExcel(file, LaptopExcelRequest.class);

            assertFalse(result.isHasError());
            assertTrue(result.getData().size() > 400);

            LaptopExcelRequest first = result.getData().get(0);
            assertNotNull(first.getName());
            assertTrue(first.getName().contains("Lenovo Yoga Slim 7 OLED"));
            assertEquals("Intel Core Ultra 7 Meteor Lake - 155H", first.getCpuTechnology());
            assertEquals("16", first.getCpuCores());
            assertEquals("22", first.getCpuThreads());
            assertNotNull(first.getCpuSpeed());
            assertTrue(first.getCpuSpeed().contains("4.80 GHz"));
            assertEquals("Intel AI Boost", first.getNpu());
            assertEquals("Lên đến 11 TOPS", first.getCpuAiPerformanceTops());
            assertEquals("Card tích hợp - Intel Arc Graphics", first.getGpuCard());

            long nonNullCpuCount = result.getData().stream()
                    .filter(item -> item.getCpuTechnology() != null && !item.getCpuTechnology().isBlank())
                    .count();
            assertTrue(nonNullCpuCount > 400, "Expected > 400 rows with non-null cpuTechnology, got " + nonNullCpuCount);
        }
    }
}
