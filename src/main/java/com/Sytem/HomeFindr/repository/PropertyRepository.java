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

    // Find properties by city
    List<Property> findByCityAndIsAvailableTrue(String city);

    // Find properties by location (city or province)
    List<Property> findByCityContainingIgnoreCaseOrProvinceContainingIgnoreCaseAndIsAvailableTrue(String city,
            String province);

    // Find properties by type - FIXED: Use String instead of PropertyType enum
    @Query("SELECT p FROM Property p WHERE p.propertyType = :propertyType AND p.isAvailable = true")
    List<Property> findByPropertyTypeAndIsAvailableTrue(@Param("propertyType") PropertyType propertyType);

    // Find properties within price range
    List<Property> findByPricePerNightBetweenAndIsAvailableTrue(BigDecimal minPrice, BigDecimal maxPrice);

    // Find properties by owner
    List<Property> findByOwnerIdAndIsAvailableTrue(Long ownerId);

    // Search properties with multiple criteria - FIXED VERSION
    @Query("SELECT p FROM Property p WHERE " +
            "(:city IS NULL OR LOWER(p.city) LIKE LOWER(CONCAT('%', :city, '%'))) AND " +
            "(:minPrice IS NULL OR p.pricePerNight >= :minPrice) AND " +
            "(:maxPrice IS NULL OR p.pricePerNight <= :maxPrice) AND " +
            "(:propertyType IS NULL OR p.propertyType = :propertyType) AND " +
            "p.isAvailable = true")
    List<Property> searchProperties(@Param("city") String city,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("propertyType") PropertyType propertyType);

    // Alternative search using native query (if JPA query has issues)
    @Query(value = "SELECT * FROM properties p WHERE " +
            "(:city IS NULL OR LOWER(p.city) LIKE LOWER(CONCAT('%', :city, '%'))) AND " +
            "(:minPrice IS NULL OR p.price_per_night >= :minPrice) AND " +
            "(:maxPrice IS NULL OR p.price_per_night <= :maxPrice) AND " +
            "(:propertyType IS NULL OR p.property_type = :propertyType) AND " +
            "p.is_available = true", nativeQuery = true)
    List<Property> searchPropertiesNative(@Param("city") String city,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("propertyType") String propertyType);

    // Find properties by multiple cities
    List<Property> findByCityInAndIsAvailableTrue(List<String> cities);

    // Find featured properties (with main image)
    List<Property> findByMainImageUrlIsNotNullAndIsAvailableTrue();

    // Find properties by status
    List<Property> findByStatusAndIsAvailableTrue(String status);
}