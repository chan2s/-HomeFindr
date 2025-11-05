package com.Sytem.HomeFindr.repository;

import com.Sytem.HomeFindr.entity.PropertyImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PropertyImageRepository extends JpaRepository<PropertyImage, Long> {

    // Find all images for a property
    List<PropertyImage> findByPropertyId(Long propertyId);

    // Delete all images for a property
    @Modifying
    @Query("DELETE FROM PropertyImage pi WHERE pi.property.id = :propertyId")
    void deleteByPropertyId(@Param("propertyId") Long propertyId);

    // ✅ NEW: Find main image for a property
    @Query("SELECT pi FROM PropertyImage pi WHERE pi.property.id = :propertyId ORDER BY pi.id ASC LIMIT 1")
    Optional<PropertyImage> findMainImageByPropertyId(@Param("propertyId") Long propertyId);

    // ✅ NEW: Count images for a property
    @Query("SELECT COUNT(pi) FROM PropertyImage pi WHERE pi.property.id = :propertyId")
    Long countByPropertyId(@Param("propertyId") Long propertyId);

    // ✅ NEW: Find images by filename pattern
    List<PropertyImage> findByFileNameContaining(String fileName);

    // ✅ NEW: Check if image exists for property
    @Query("SELECT CASE WHEN COUNT(pi) > 0 THEN true ELSE false END FROM PropertyImage pi WHERE pi.property.id = :propertyId AND pi.fileName = :fileName")
    boolean existsByPropertyIdAndFileName(@Param("propertyId") Long propertyId, @Param("fileName") String fileName);
}