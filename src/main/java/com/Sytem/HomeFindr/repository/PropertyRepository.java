package com.Sytem.HomeFindr.repository;

import com.Sytem.HomeFindr.entity.Property;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public interface PropertyRepository extends JpaRepository<Property, Long> {

        // ✅ FIXED: Find available properties (using 'isAvailable' field)
        List<Property> findByIsAvailableTrue();

        // ✅ Alias for backward compatibility
        default List<Property> findByAvailableTrue() {
                return findByIsAvailableTrue();
        }

        // ✅ FIXED: Find properties by owner
        List<Property> findByOwnerId(Long ownerId);

        // ✅ FIXED: Find properties by location (case insensitive)
        List<Property> findByLocationContainingIgnoreCase(String location);

        // ✅ FIXED: Find available properties by location
        List<Property> findByLocationContainingIgnoreCaseAndIsAvailableTrue(String location);

        // ✅ FIXED: Find properties by property type
        List<Property> findByPropertyType(Property.PropertyType propertyType);

        // ✅ FIXED: Find available properties by price range
        List<Property> findByPricePerNightLessThanEqualAndIsAvailableTrue(BigDecimal maxPrice);

        // ✅ FIXED: Find available properties by minimum guests
        List<Property> findByMaxGuestsGreaterThanEqualAndIsAvailableTrue(Integer minGuests);

        // ✅ FIXED: Search properties with multiple parameters
        @Query("SELECT p FROM Property p WHERE " +
                        "(:location IS NULL OR LOWER(p.location) LIKE LOWER(CONCAT('%', :location, '%'))) AND " +
                        "(:propertyType IS NULL OR p.propertyType = :propertyType) AND " +
                        "(:maxPrice IS NULL OR p.pricePerNight <= :maxPrice) AND " +
                        "(:minGuests IS NULL OR p.maxGuests >= :minGuests) AND " +
                        "p.isAvailable = true")
        List<Property> searchProperties(@Param("location") String location,
                        @Param("propertyType") String propertyType,
                        @Param("maxPrice") BigDecimal maxPrice,
                        @Param("minGuests") Integer minGuests);

        // ✅ FIXED: Simple search by location only
        @Query("SELECT p FROM Property p WHERE " +
                        "(LOWER(p.location) LIKE LOWER(CONCAT('%', :location, '%')) OR " +
                        "LOWER(p.city) LIKE LOWER(CONCAT('%', :location, '%')) OR " +
                        "LOWER(p.title) LIKE LOWER(CONCAT('%', :location, '%'))) AND " +
                        "p.isAvailable = true")
        List<Property> searchProperties(@Param("location") String location);

        // ✅ FIXED: Find available properties by owner
        @Query("SELECT p FROM Property p WHERE p.owner.id = :ownerId AND p.isAvailable = true")
        List<Property> findAvailablePropertiesByOwner(@Param("ownerId") Long ownerId);

        // ✅ FIXED: Count properties by owner
        @Query("SELECT COUNT(p) FROM Property p WHERE p.owner.id = :ownerId")
        Long countByOwnerId(@Param("ownerId") Long ownerId);

        // ✅ FIXED: Find properties by city (case insensitive)
        @Query("SELECT p FROM Property p WHERE LOWER(p.city) LIKE LOWER(CONCAT('%', :city, '%')) AND p.isAvailable = true")
        List<Property> findByCityIgnoreCase(@Param("city") String city);

        // ✅ FIXED: Find properties by type and availability
        List<Property> findByPropertyTypeAndIsAvailableTrue(Property.PropertyType propertyType);

        // ✅ FIXED: Find properties with ratings above threshold
        @Query("SELECT p FROM Property p WHERE p.rating >= :minRating AND p.isAvailable = true ORDER BY p.rating DESC")
        List<Property> findByRatingGreaterThanEqualAndIsAvailableTrue(@Param("minRating") Double minRating);

        // ✅ Alias for backward compatibility
        default List<Property> findByRatingGreaterThanEqualAndAvailableTrue(@Param("minRating") Double minRating) {
                return findByRatingGreaterThanEqualAndIsAvailableTrue(minRating);
        }

        // ✅ NEW: Find boarding houses by rent type
        @Query("SELECT p FROM Property p WHERE p.propertyType = 'BOARDING_HOUSE' AND p.rentType = :rentType AND p.isAvailable = true")
        List<Property> findBoardingHousesByRentType(@Param("rentType") Property.RentType rentType);

        // ✅ NEW: Find properties with minimum capacity
        @Query("SELECT p FROM Property p WHERE (p.totalCapacity >= :minCapacity OR p.maxGuests >= :minCapacity) AND p.isAvailable = true")
        List<Property> findByMinimumCapacity(@Param("minCapacity") Integer minCapacity);

        // ✅ NEW: Find boarding houses with available beds
        @Query("SELECT p FROM Property p WHERE p.propertyType = 'BOARDING_HOUSE' AND p.totalCapacity > 0 AND p.isAvailable = true")
        List<Property> findAvailableBoardingHouses();

        // ✅ NEW: Find properties by city (for similar properties)
        @Query("SELECT p FROM Property p WHERE p.city = :city AND p.isAvailable = true")
        List<Property> findByCity(@Param("city") String city);

        @Query("SELECT p FROM Property p WHERE p.hotelName = :hotelName AND p.isAvailable = true")
        List<Property> findByHotelNameAndAvailable(@Param("hotelName") String hotelName);
}