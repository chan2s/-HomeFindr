package com.Sytem.HomeFindr.repository;

import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.PropertyType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public interface PropertyRepository extends JpaRepository<Property, Long> {

        // ✅ NEW: Get ALL properties by owner (including inactive ones) - FOR OWNER
        // DASHBOARD
        List<Property> findByOwnerId(Long ownerId);

        // Get only AVAILABLE properties by owner - FOR PUBLIC LISTINGS
        List<Property> findByOwnerIdAndIsAvailableTrue(Long ownerId);

        // Find by city
        List<Property> findByCityAndIsAvailableTrue(String city);

        // Find by property type
        List<Property> findByPropertyTypeAndIsAvailableTrue(PropertyType propertyType);

        // Find by price range
        List<Property> findByPricePerNightBetweenAndIsAvailableTrue(BigDecimal minPrice, BigDecimal maxPrice);

        // Search by location (city or province)
        @Query("SELECT p FROM Property p WHERE (LOWER(p.city) LIKE LOWER(CONCAT('%', :city, '%')) OR LOWER(p.province) LIKE LOWER(CONCAT('%', :province, '%'))) AND p.isAvailable = true")
        List<Property> findByCityContainingIgnoreCaseOrProvinceContainingIgnoreCaseAndIsAvailableTrue(
                        @Param("city") String city,
                        @Param("province") String province);

        // Get all available properties
        List<Property> findByIsAvailableTrue();

        // Count properties by owner
        Long countByOwnerId(Long ownerId);

        // Count available properties by owner
        Long countByOwnerIdAndIsAvailableTrue(Long ownerId);

        // ✅ NEW: Find properties with images
        @Query("SELECT p FROM Property p WHERE p.imageUrls IS NOT NULL AND p.imageUrls != ''")
        List<Property> findPropertiesWithImages();

        // ✅ NEW: Find properties by multiple criteria with images
        @Query("SELECT p FROM Property p WHERE p.city = :city AND p.isAvailable = true AND p.imageUrls IS NOT NULL")
        List<Property> findByCityAndAvailableAndHasImages(@Param("city") String city);
}