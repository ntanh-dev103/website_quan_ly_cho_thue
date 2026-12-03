package com.rentalshop.backend.product.repository;
import com.rentalshop.backend.contract.entity.ContractDetail;

import com.rentalshop.backend.product.entity.ProductItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ProductItemRepository extends JpaRepository<ProductItem, Long> {

    List<ProductItem> findByProductId(Long productId);

    @Query("SELECT p FROM ProductItem p WHERE p.product.id = :productId AND p.status = 'AVAILABLE' AND p.id NOT IN (" +
           "SELECT cd.item.id FROM ContractDetail cd JOIN cd.contract c " +
           "WHERE c.status IN ('ACTIVE', 'OVERDUE', 'PENDING_DEPOSIT', 'PENDING') AND c.startDate < :endDate AND c.endDate > :startDate)")
    List<ProductItem> findAvailableItemsForRent(
            @Param("productId") Long productId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    @Query("SELECT COUNT(cd) FROM ContractDetail cd JOIN cd.contract c " +
           "WHERE cd.item.id IN :itemIds AND c.status IN ('ACTIVE', 'OVERDUE', 'PENDING_DEPOSIT', 'PENDING') " +
           "AND c.startDate < :endDate AND c.endDate > :startDate")
    Long countConflictingContractsForItemIds(
            @Param("itemIds") List<Long> itemIds,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM ProductItem p WHERE p.id IN :ids")
    List<ProductItem> findByIdsWithLock(@Param("ids") List<Long> ids);

    @Query(value = "SELECT status, COUNT(*) FROM product_items GROUP BY status", nativeQuery = true)
    List<Object[]> countItemsByStatus();

    @Query("SELECT p FROM ProductItem p WHERE (:merchantId IS NULL OR p.product.merchant.id = :merchantId) ORDER BY p.id DESC")
    List<ProductItem> findByMerchantId(@Param("merchantId") Long merchantId);

    @Query("SELECT COUNT(p) FROM ProductItem p WHERE (:merchantId IS NULL OR p.product.merchant.id = :merchantId)")
    Long countByMerchantId(@Param("merchantId") Long merchantId);

    @Query("SELECT COUNT(p) FROM ProductItem p WHERE (:merchantId IS NULL OR p.product.merchant.id = :merchantId) AND p.status = :status")
    Long countByMerchantIdAndStatus(@Param("merchantId") Long merchantId, @Param("status") com.rentalshop.backend.product.enums.ItemStatus status);

    boolean existsBySerialNumber(String serialNumber);

    boolean existsByBarcode(String barcode);
}
