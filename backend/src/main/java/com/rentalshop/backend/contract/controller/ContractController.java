package com.rentalshop.backend.contract.controller;

import com.rentalshop.backend.auth.entity.Role;
import com.rentalshop.backend.auth.entity.User;
import com.rentalshop.backend.common.response.ApiResponse;
import com.rentalshop.backend.common.response.PaginationResponse;
import com.rentalshop.backend.contract.dto.response.ContractResponse;
import com.rentalshop.backend.contract.dto.request.CreateContractRequest;
import com.rentalshop.backend.contract.dto.request.DamageAssessmentRequest;
import com.rentalshop.backend.contract.dto.request.ReturnItemsRequest;
import com.rentalshop.backend.contract.enums.ContractStatus;
import com.rentalshop.backend.contract.service.ContractService;
import com.rentalshop.backend.customer.entity.Customer;
import com.rentalshop.backend.customer.repository.CustomerRepository;
import com.rentalshop.backend.security.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/contracts")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class ContractController {

    private final ContractService contractService;
    private final SecurityUtils securityUtils;
    private final CustomerRepository customerRepository;

    @PostMapping
    public ResponseEntity<ApiResponse<ContractResponse>> createContract(@Valid @RequestBody CreateContractRequest request) {
        return ResponseEntity.status(201).body(ApiResponse.created(contractService.createContract(request)));
    }

    @PutMapping("/{id}/deposit")
    public ResponseEntity<ApiResponse<ContractResponse>> depositContract(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(contractService.depositContract(id)));
    }

    @PreAuthorize("hasAnyRole('MERCHANT', 'ADMIN')")
    @PutMapping("/{id}/handover")
    public ResponseEntity<ApiResponse<ContractResponse>> handoverContract(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(contractService.handoverContract(id)));
    }

    @PostMapping("/{id}/return-items")
    public ResponseEntity<ApiResponse<ContractResponse>> returnItems(
            @PathVariable Long id,
            @Valid @RequestBody ReturnItemsRequest request) {
        return ResponseEntity.ok(ApiResponse.success(contractService.returnItems(id, request)));
    }

    @PreAuthorize("hasAnyRole('MERCHANT', 'ADMIN')")
    @PostMapping("/{id}/damage-assessment")
    public ResponseEntity<ApiResponse<ContractResponse>> assessDamage(
            @PathVariable Long id,
            @Valid @RequestBody DamageAssessmentRequest request) {
        return ResponseEntity.ok(ApiResponse.success(contractService.assessDamage(id, request)));
    }

    @PutMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<ContractResponse>> cancelContract(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(contractService.cancelContract(id)));
    }

    @PostMapping("/{id}/extend")
    public ResponseEntity<ApiResponse<ContractResponse>> extendContract(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(contractService.extendContract(id)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PaginationResponse<ContractResponse>>> getContracts(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) ContractStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        Sort sort = direction.equalsIgnoreCase("asc") ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        // Security: Non-admin & non-merchant callers can only query their own contracts
        if (!securityUtils.isAdmin() && !securityUtils.hasRole(Role.MERCHANT)) {
            User currentUser = securityUtils.getCurrentUser().orElse(null);
            if (currentUser != null) {
                Customer c = customerRepository.findByEmail(currentUser.getEmail())
                        .or(() -> customerRepository.findByPhone(currentUser.getPhone()))
                        .orElse(null);
                if (c != null) {
                    customerId = c.getId();
                } else {
                    return ResponseEntity.ok(ApiResponse.success(PaginationResponse.from(Page.empty(pageable))));
                }
            }
        }

        Page<ContractResponse> contracts = contractService.getContracts(customerId, status, pageable);
        return ResponseEntity.ok(ApiResponse.success(PaginationResponse.from(contracts)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ContractResponse>> getContractById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(contractService.getContractById(id)));
    }
}
