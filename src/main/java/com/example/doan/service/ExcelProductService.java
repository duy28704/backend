package com.example.doan.service;


import com.example.doan.dto.LaptopRequest;
import com.example.doan.excel.ExcelColumn;
import com.example.doan.response.ExcelError;
import com.example.doan.response.ExcelResult;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;


import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.Normalizer;
import java.util.*;

@Service
@Slf4j
public class ExcelProductService {

    private final DataFormatter formatter = new DataFormatter();

    public <T> ExcelResult<T> importExcel(
            MultipartFile file,
            Class<T> clazz
    ) throws Exception {

        log.info("Bắt đầu phân tích tệp Excel: '{}' cho thực thể {}", file.getOriginalFilename(), clazz.getSimpleName());
        List<T> result = new ArrayList<>();

        // Danh sách lỗi trong quá trình import
        List<ExcelError> errors = new ArrayList<>();

        // Set dùng để kiểm tra duplicate trong Excel
        Set<Object> excelUniqueCheck = new HashSet<>();

        // Auto close workbook để tránh leak memory
        try (Workbook workbook = new XSSFWorkbook(file.getInputStream())) {

            // Lấy sheet đầu tiên
            Sheet sheet = workbook.getSheetAt(0);

            // Map header Excel -> index column
            Map<String, Integer> headerMap = buildHeader(sheet.getRow(0));

            // Duyệt từng dòng dữ liệu (bỏ header = row 0)
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {

                Row row = sheet.getRow(i);

                // Nếu dòng null thì bỏ qua
                if (row == null) continue;

                // Tạo object mới (LaptopRequest, Product,...)
                T obj = clazz.getDeclaredConstructor().newInstance();

                // Check lỗi theo từng row
                boolean rowHasError = false;

                // Duyệt từng field trong class (reflection)
                for (Field field : clazz.getDeclaredFields()) {

                    // Chỉ xử lý field có annotation @ExcelColumn
                    if (!field.isAnnotationPresent(ExcelColumn.class)) continue;

                    ExcelColumn col = field.getAnnotation(ExcelColumn.class);

                    // Lấy dữ liệu từ Excel theo tên cột (hỗ trợ aliases)
                    String rawValue = get(row, headerMap, col);

                    // ========== REQUIRED VALIDATION ==========
                    if (col.required() && (rawValue == null || rawValue.isBlank())) {
                        log.warn("Dòng {} lỗi: Cột '{}' là bắt buộc nhưng không có dữ liệu", i + 1, col.value());
                        errors.add(new ExcelError(
                                i + 1, // +1 vì Excel bắt đầu từ 1
                                col.value(),
                                "Field required"
                        ));
                        rowHasError = true;
                        continue;
                    }

                    // Convert String -> đúng kiểu field (Integer, Double,...)
                    Object converted = convert(field.getType(), rawValue);

                    // ========== UNIQUE CHECK (trong Excel) ==========
                    if (col.unique() && converted != null) {

                        // Nếu đã tồn tại trong Set → duplicate
                        if (!excelUniqueCheck.add(converted)) {
                            log.warn("Dòng {} lỗi: Cột '{}' chứa dữ liệu trùng lặp trong Excel: '{}'", i + 1, col.value(), converted);
                            errors.add(new ExcelError(
                                    i + 1,
                                    col.value(),
                                    "Duplicate in Excel"
                             ));
                            rowHasError = true;
                        }
                    }

                    // Cho phép set private field
                    field.setAccessible(true);

                    // Gán value vào object
                    field.set(obj, converted);
                }

                // Nếu row không có lỗi → add vào result
                if (!rowHasError) {
                    result.add(obj);
                }
            }
        }

        log.info("Phân tích tệp Excel hoàn tất. Thành công: {}, Thất bại (Lỗi): {}", result.size(), errors.size());
        return new ExcelResult<>(result, errors);
    }



    private Map<String, Integer> buildHeader(Row row) {
        Map<String, Integer> map = new HashMap<>();
        if (row == null) return map;

        for (Cell cell : row) {
            map.put(normalizeHeader(formatter.formatCellValue(cell)), cell.getColumnIndex());
        }

        return map;
    }

    private String normalizeHeader(String raw) {
        if (raw == null) return "";
        return Normalizer.normalize(raw, Normalizer.Form.NFC)
                .trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT)
                .replace("hoạ", "họa")
                .replace("hoả", "hỏa")
                .replace("toà", "tòa");
    }

    // ================= VALUE =================

    private String get(Row row, Map<String, Integer> map, ExcelColumn col) {
        Integer idx = map.get(normalizeHeader(col.value()));
        if (idx == null) {
            for (String alias : col.aliases()) {
                idx = map.get(normalizeHeader(alias));
                if (idx != null) {
                    break;
                }
            }
        }
        if (idx == null) return null;

        Cell cell = row.getCell(idx);
        if (cell == null) return null;

        String value = formatter.formatCellValue(cell).trim();

        return value.isEmpty() ? null : value;
    }



    private Object convert(Class<?> type, String value) {

        if (value == null) return null;

        try {

            if (type == String.class) return value;

            if (type == Integer.class)
                return Integer.parseInt(value.replaceAll("[^0-9]", ""));

            if (type == Double.class)
                return Double.parseDouble(value.replaceAll("[^0-9.]", ""));

            if (type == Long.class)
                return Long.parseLong(value.replaceAll("[^0-9]", ""));

        } catch (Exception e) {
            return null;
        }

        return null;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private void setBuilder(LaptopRequest.LaptopRequestBuilder builder, String fieldName, Object value) {

        try {
            Method method = builder.getClass().getMethod(fieldName, value != null ? value.getClass() : String.class);
            method.invoke(builder, value);
        } catch (Exception ignored) {
            // fallback: bỏ qua field nếu mapping lỗi
        }
    }


}
