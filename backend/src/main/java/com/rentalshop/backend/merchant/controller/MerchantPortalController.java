package com.rentalshop.backend.merchant.controller;

import com.rentalshop.backend.common.response.ApiResponse;
import com.rentalshop.backend.contract.dto.response.ContractResponse;
import com.rentalshop.backend.contract.enums.ContractStatus;
import com.rentalshop.backend.merchant.dto.response.MerchantRevenueStatsResponse;
import com.rentalshop.backend.merchant.service.MerchantPortalService;
import com.rentalshop.backend.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/merchant")
@PreAuthorize("hasAnyRole('MERCHANT', 'ADMIN')")
@RequiredArgsConstructor
public class MerchantPortalController {

    private final MerchantPortalService merchantPortalService;
    private final SecurityUtils securityUtils;

    private Long resolveEffectiveMerchantId(Long requestedMerchantId) {
        if (securityUtils.isAdmin() && requestedMerchantId != null) {
            return requestedMerchantId;
        }
        return securityUtils.getCurrentUserId().orElse(requestedMerchantId);
    }

    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<MerchantRevenueStatsResponse>> getStats(
            @RequestParam(required = false) Long merchantId) {
        Long effectiveId = resolveEffectiveMerchantId(merchantId);
        return ResponseEntity.ok(ApiResponse.success(merchantPortalService.getMerchantStats(effectiveId)));
    }

    @GetMapping("/contracts")
    public ResponseEntity<ApiResponse<Page<ContractResponse>>> getMerchantContracts(
            @RequestParam(required = false) Long merchantId,
            @RequestParam(required = false) ContractStatus status,
            @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        Long effectiveId = resolveEffectiveMerchantId(merchantId);
        return ResponseEntity.ok(ApiResponse.success(merchantPortalService.getMerchantContracts(effectiveId, status, pageable)));
    }

    @PutMapping("/contracts/{id}/approve")
    public ResponseEntity<ApiResponse<ContractResponse>> approveContract(
            @PathVariable Long id,
            @RequestParam(required = false) Long merchantId) {
        Long effectiveId = resolveEffectiveMerchantId(merchantId);
        return ResponseEntity.ok(ApiResponse.success(merchantPortalService.approveContract(id, effectiveId)));
    }

    @PutMapping("/contracts/{id}/reject")
    public ResponseEntity<ApiResponse<ContractResponse>> rejectContract(
            @PathVariable Long id,
            @RequestParam(required = false) Long merchantId,
            @RequestBody(required = false) Map<String, String> body) {
        Long effectiveId = resolveEffectiveMerchantId(merchantId);
        String reason = (body != null) ? body.get("reason") : null;
        return ResponseEntity.ok(ApiResponse.success(merchantPortalService.rejectContract(id, effectiveId, reason)));
    }
}
