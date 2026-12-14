package com.example.doan.repository;


import com.example.doan.entity.Laptop;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface LaptopRepository extends JpaRepository<Laptop, Long> {

    @Override
    @EntityGraph(attributePaths = {"brandEntity", "categoryEntity"})
    List<Laptop> findAll();

    @Override
    @EntityGraph(attributePaths = {"brandEntity", "categoryEntity"})
    Optional<Laptop> findById(Long id);

    @EntityGraph(attributePaths = {"brandEntity", "categoryEntity"})
    List<Laptop> findByDeleted(boolean deleted);

    @EntityGraph(attributePaths = {"brandEntity", "categoryEntity"})
    List<Laptop> findByProductIdIn(Collection<Long> ids);

    @EntityGraph(attributePaths = {"brandEntity", "categoryEntity"})
    List<Laptop> findByBrandIdAndDeletedFalse(Long brandId);

    @EntityGraph(attributePaths = {"brandEntity", "categoryEntity"})
    List<Laptop> findByCategoryIdAndDeletedFalse(Long categoryId);

    long countByBrandId(Long brandId);

    long countByCategoryId(Long categoryId);

    Optional<Laptop> findByLink(String link);

    Optional<Laptop> findByNameIgnoreCase(String name);

    @EntityGraph(attributePaths = {"brandEntity", "categoryEntity"})
    @Query("SELECT l FROM Laptop l LEFT JOIN l.brandEntity b LEFT JOIN l.categoryEntity c WHERE l.deleted = false AND " +
           "(:query IS NULL OR :query = '' OR " +
           "LOWER(l.name) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
           "LOWER(b.name) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
           "LOWER(c.name) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
           "LOWER(l.description) LIKE LOWER(CONCAT('%', :query, '%'))) AND " +
           "(:brand IS NULL OR :brand = '' OR LOWER(b.name) = LOWER(:brand)) AND " +
           "(:category IS NULL OR :category = '' OR LOWER(c.name) = LOWER(:category))")
    List<Laptop> searchLaptopsWithFilters(
            @Param("query") String query,
            @Param("brand") String brand,
            @Param("category") String category
    );
}