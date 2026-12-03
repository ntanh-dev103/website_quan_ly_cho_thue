package com.rentalshop.backend.contract.service.impl;

import com.rentalshop.backend.contract.service.ContractService;
import com.rentalshop.backend.contract.service.PaymentGatewayService;
import com.rentalshop.backend.contract.service.ThirdPartyLogisticsService;
import com.rentalshop.backend.product.service.ProductItemStateService;
import com.rentalshop.backend.product.entity.ProductItem;
import com.rentalshop.backend.contract.enums.PaymentType;
import com.rentalshop.backend.contract.enums.EscrowStatus;
import com.rentalshop.backend.contract.entity.Payment;
import com.rentalshop.backend.product.enums.ItemStatus;
import com.rentalshop.backend.customer.entity.Customer;
import com.rentalshop.backend.customer.enums.CustomerTier;
import com.rentalshop.backend.contract.enums.ContractStatus;
import com.rentalshop.backend.contract.entity.ContractDetail;
import com.rentalshop.backend.contract.entity.Contract;
import com.rentalshop.backend.contract.dto.response.ContractResponse;
import com.rentalshop.backend.contract.dto.response.ContractDetailResponse;
import com.rentalshop.backend.contract.dto.request.CreateContractRequest;
import com.rentalshop.backend.contract.dto.request.DamageAssessmentRequest;
import com.rentalshop.backend.contract.dto.request.ReturnItemsRequest;

import com.rentalshop.backend.common.exception.BadRequestException;
import com.rentalshop.backend.common.exception.ConflictException;
import com.rentalshop.backend.common.exception.NotFoundException;
import com.rentalshop.backend.contract.repository.ContractRepository;
import com.rentalshop.backend.customer.repository.CustomerRepository;
import com.rentalshop.backend.contract.repository.PaymentRepository;
import com.rentalshop.backend.product.repository.ProductItemRepository;
import com.rentalshop.backend.auth.entity.User;
import com.rentalshop.backend.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ContractServiceImpl implements ContractService {
    private final ContractRepository contractRepository;
    private final CustomerRepository customerRepository;
    private final ProductItemRepository productItemRepository;
    private final com.rentalshop.backend.product.repository.ProductRepository productRepository;
    private final PaymentRepository paymentRepository;
    private final ProductItemStateService stateService;
    private final PaymentGatewayService paymentGatewayService;
    private final ThirdPartyLogisticsService logisticsService;
    private final SecurityUtils securityUtils;

    @Transactional
    public ContractResponse createContract(CreateContractRequest request) {
        if (request.getStartDate().isAfter(request.getEndDate())) {
            throw new BadRequestException("Ngày bắt đầu phải trước ngày kết thúc");
        }

        Customer customer = null;
        if (request.getCustomerId() != null) {
            customer = customerRepository.findById(request.getCustomerId()).orElse(null);
        }
        if (customer == null) {
            User currentUser = securityUtils.getCurrentUser().orElse(null);
            if (currentUser != null) {
                customer = customerRepository.findByEmail(currentUser.getEmail())
                        .or(() -> customerRepository.findByPhone(currentUser.getPhone()))
                        .orElseGet(() -> customerRepository.save(Customer.builder()
                                .fullName(currentUser.getFullName())
                                .phone(currentUser.getPhone() != null && !currentUser.getPhone().isBlank() ? currentUser.getPhone() : "090" + (1000000 + (int)(Math.random() * 8999999)))
                                .cccd("001202" + (100000 + (int)(Math.random() * 899999)))
                                .email(currentUser.getEmail() != null ? currentUser.getEmail() : currentUser.getUsername())
                                .address(currentUser.getAddress() != null ? currentUser.getAddress() : "Việt Nam")
                                .tier(CustomerTier.STANDARD)
                                .totalSpent(0.0)
                                .isDeleted(false)
                                .build()));
            }
        }
        if (customer == null) {
            throw new BadRequestException("Vui lòng đăng nhập hoặc cung cấp customerId hợp lệ để tạo hợp đồng");
        }

        List<ProductItem> items = new ArrayList<>();
        if (request.getItemIds() != null && !request.getItemIds().isEmpty()) {
            items = productItemRepository.findByIdsWithLock(request.getItemIds());
            if (items.size() != request.getItemIds().size()) {
                throw new BadRequestException("Một số vật phẩm không tồn tại");
            }
            for (ProductItem item : items) {
                if (item.getStatus() != ItemStatus.AVAILABLE) {
                    throw new ConflictException("Thiết bị " + item.getSkuCode() + " hiện không sẵn sàng");
                }
            }
            Long conflicts = productItemRepository.countConflictingContractsForItemIds(
                    request.getItemIds(), request.getStartDate(), request.getEndDate());
            if (conflicts != null && conflicts > 0) {
                throw new ConflictException("Một hoặc nhiều thiết bị đã có hợp đồng thuê trong khoảng thời gian này");
            }
        } else if (request.getProductId() != null) {
            com.rentalshop.backend.product.entity.Product product = productRepository.findById(request.getProductId())
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy sản phẩm ID: " + request.getProductId()));
            
            int qty = (request.getQuantity() != null && request.getQuantity() > 0) ? request.getQuantity() : 1;
            List<ProductItem> availables = productItemRepository.findAvailableItemsForRent(
                    product.getId(), request.getStartDate(), request.getEndDate());

            if (availables.size() < qty) {
                List<ProductItem> existingItems = productItemRepository.findByProductId(product.getId());
                if (existingItems.isEmpty()) {
                    for (int i = 1; i <= Math.max(3, qty); i++) {
                        ProductItem pi = ProductItem.builder()
                                .product(product)
                                .skuCode("SKU-" + product.getId() + "-" + String.format("%03d", i))
                                .status(ItemStatus.AVAILABLE)
                                .notes("Kho sẵn sàng")
                                .build();
                        productItemRepository.save(pi);
                    }
                    availables = productItemRepository.findAvailableItemsForRent(
                            product.getId(), request.getStartDate(), request.getEndDate());
                }
            }

            if (availables.size() < qty) {
                throw new ConflictException("Sản phẩm đã hết hàng trong khoảng thời gian đã chọn");
            }
            items = availables.subList(0, qty);
        } else {
            throw new BadRequestException("Vui lòng cung cấp productId hoặc itemIds");
        }

        double totalRentPricePerDay = 0.0;
        double totalItemMarketValue = 0.0;
        for (ProductItem item : items) {
            totalRentPricePerDay += item.getProduct().getRentPrice();
            double depPrice = item.getProduct().getDepositPrice() != null ? item.getProduct().getDepositPrice() : item.getProduct().getRentPrice() * 5;
            totalItemMarketValue += depPrice;
        }

        long days = ChronoUnit.DAYS.between(request.getStartDate().toLocalDate(), request.getEndDate().toLocalDate()) + 1;
        if (days <= 0) days = 1;

        double totalRentFee = totalRentPricePerDay * days;

        // Dynamic Deposit Rate based on Customer Tier:
        // C1: 40%, C2: 30%, C3: 15%, C4: 0%
        double depositRate = 0.40;
        String tierStr = "";
        User currentUser = securityUtils.getCurrentUser().orElse(null);
        if (currentUser != null && currentUser.getCustomerTier() != null) {
            tierStr = currentUser.getCustomerTier().toUpperCase();
        } else if (customer.getTier() != null) {
            tierStr = customer.getTier().name();
        }

        if ("C4".equals(tierStr) || "DIAMOND".equalsIgnoreCase(tierStr) || "VIP".equalsIgnoreCase(tierStr) || customer.getTier() == CustomerTier.VIP) {
            depositRate = 0.0;
        } else if ("C3".equals(tierStr) || "GOLD".equalsIgnoreCase(tierStr)) {
            depositRate = 0.15;
        } else if ("C2".equals(tierStr) || "SILVER".equalsIgnoreCase(tierStr)) {
            depositRate = 0.30;
        } else {
            depositRate = 0.40;
        }

        double depositAmount = Math.round(totalItemMarketValue * depositRate);
        double deliveryFee = request.getDeliveryFee() != null ? request.getDeliveryFee() : 0.0;
        if (deliveryFee == 0.0 && request.getDeliveryAddress() != null && !request.getDeliveryAddress().trim().isEmpty()) {
            String addr = request.getDeliveryAddress().toLowerCase();
            if (addr.contains("hồ chí minh") || addr.contains("hcm") || addr.contains("hà nội") || addr.contains("đà nẵng")) {
                deliveryFee = 30000.0;
            } else {
                deliveryFee = 50000.0;
            }
        }

        Contract contract = Contract.builder()
                .customer(customer)
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .totalRentFee(totalRentFee)
                .depositAmount(depositAmount)
                .deliveryAddress(request.getDeliveryAddress() != null ? request.getDeliveryAddress() : customer.getAddress())
                .deliveryFee(deliveryFee)
                .penaltyFee(0.0)
                .compensationFee(0.0)
                .refundAmount(0.0)
                .paymentMethod(request.getPaymentMethod())
                .status(ContractStatus.PENDING_DEPOSIT)
                .escrowStatus(EscrowStatus.HELD)
                .build();

        List<ContractDetail> details = items.stream()
                .map(item -> ContractDetail.builder()
                        .contract(contract)
                        .item(item)
                        .isReturned(false)
                        .isDamaged(false)
                        .build())
                .collect(Collectors.toList());

        contract.setDetails(details);
        Contract savedContract = contractRepository.save(contract);

        return mapToDto(savedContract);
    }


    @Transactional
    public ContractResponse depositContract(Long id) {
        Contract contract = contractRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hợp đồng ID: " + id));

        if (contract.getStatus() != ContractStatus.PENDING_DEPOSIT && contract.getStatus() != ContractStatus.DRAFT && contract.getStatus() != ContractStatus.PENDING) {
            throw new BadRequestException("Hợp đồng không ở trạng thái chờ đặt cọc (hiện tại: " + contract.getStatus() + ")");
        }

        contract.setStatus(ContractStatus.ACTIVE);

        // --- Zero-Sum Ledger: Rent Fee ---
        String trxRent = UUID.randomUUID().toString();
        recordTransaction(contract, PaymentType.RENT_FEE, contract.getTotalRentFee(),
                "CUST_" + contract.getCustomer().getId(), "SYS_RENT", trxRent);

        // --- Ledger: Deposit Amount ---
        if (contract.getDepositAmount() > 0) {
            String trxDeposit = UUID.randomUUID().toString();
            recordTransaction(contract, PaymentType.DEPOSIT, contract.getDepositAmount(),
                    "CUST_" + contract.getCustomer().getId(), "SYS_DEP", trxDeposit);
        }

        // Cập nhật trạng thái các items sang RENTED
        if (contract.getDetails() != null) {
            for (ContractDetail detail : contract.getDetails()) {
                stateService.transitionStatus(detail.getItem().getId(), ItemStatus.RENTED);
            }
        }

        return mapToDto(contractRepository.save(contract));
    }

    @Transactional
    public ContractResponse handoverContract(Long id) {
        Contract contract = contractRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hợp đồng ID: " + id));

        if (contract.getStatus() == ContractStatus.PENDING_DEPOSIT || contract.getStatus() == ContractStatus.PENDING) {
            return depositContract(id);
        }

        contract.setStatus(ContractStatus.ACTIVE);
        return mapToDto(contractRepository.save(contract));
    }

    @Transactional
    public ContractResponse returnItems(Long id, ReturnItemsRequest request) {
        Contract contract = contractRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hợp đồng"));

        if (contract.getStatus() != ContractStatus.ACTIVE && contract.getStatus() != ContractStatus.OVERDUE) {
            throw new BadRequestException("Hợp đồng không ở trạng thái có thể trả hàng (hiện tại: " + contract.getStatus() + ")");
        }

        LocalDateTime returnDate = request.getActualReturnDate() != null ? request.getActualReturnDate() : LocalDateTime.now();

        List<Long> returnedIds = request.getReturnedItemIds() != null ? request.getReturnedItemIds() : new ArrayList<>();
        List<Long> damagedIds = request.getDamagedItemIds() != null ? request.getDamagedItemIds() : new ArrayList<>();

        if (contract.getDetails() != null) {
            for (ContractDetail detail : contract.getDetails()) {
                Long itemId = detail.getItem().getId();
                if (returnedIds.isEmpty() || returnedIds.contains(itemId) || damagedIds.contains(itemId)) {
                    detail.setIsReturned(true);
                    detail.setActualReturnDate(returnDate);
                    if (damagedIds.contains(itemId)) {
                        detail.setIsDamaged(true);
                        stateService.transitionStatus(itemId, ItemStatus.DAMAGED);
                    }
                }
            }
        }

        // Chuyển sang trạng thái RETURNED để chờ lập biên bản thẩm định hoặc hoàn tất
        contract.setStatus(ContractStatus.RETURNED);

        // --- V2.0 Rule 7: 3PL Fallback ---
        try {
            String trackingNumber = logisticsService.createReturnShipment(contract.getId());
            log.info("3PL return shipment created: {} for contract {}", trackingNumber, contract.getId());
        } catch (Exception e) {
            String manualCode = logisticsService.generateManualReturnCode();
            contract.setManualReturnCode(manualCode);
            log.warn("3PL API failed for contract {}. Manual return code issued: {}", contract.getId(), manualCode);
        }

        return mapToDto(contractRepository.save(contract));
    }

    @Transactional
    public ContractResponse assessDamage(Long id, DamageAssessmentRequest request) {
        Contract contract = contractRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hợp đồng"));

        LocalDateTime returnDate = request.getActualReturnDate() != null ? request.getActualReturnDate() : LocalDateTime.now();

        long daysLate = 0;
        if (returnDate.toLocalDate().isAfter(contract.getEndDate().toLocalDate())) {
            daysLate = ChronoUnit.DAYS.between(contract.getEndDate().toLocalDate(), returnDate.toLocalDate());
            if (daysLate <= 0) daysLate = 1;
        }

        double newPenalty = Math.min(contract.getTotalRentFee(), contract.getTotalRentFee() * 0.05 * daysLate);
        contract.setPenaltyFee(contract.getPenaltyFee() + newPenalty);

        double compensation = request.getCompensationFee() != null ? request.getCompensationFee() : 0.0;
        contract.setCompensationFee(compensation);
        if (request.getNotes() != null) {
            contract.setDamageAssessmentNotes(request.getNotes());
        }

        List<Long> damagedIds = request.getDamagedItemIds() != null ? request.getDamagedItemIds() : new ArrayList<>();
        List<Long> returnedIds = request.getReturnedItemIds() != null ? request.getReturnedItemIds() : new ArrayList<>();

        if (contract.getDetails() != null) {
            for (ContractDetail detail : contract.getDetails()) {
                Long itemId = detail.getItem().getId();
                boolean isItemReturned = Boolean.TRUE.equals(detail.getIsReturned())
                        || (returnedIds.isEmpty() && damagedIds.isEmpty())
                        || returnedIds.contains(itemId)
                        || damagedIds.contains(itemId);

                if (isItemReturned) {
                    detail.setIsReturned(true);
                    detail.setActualReturnDate(returnDate);
                    if (damagedIds.contains(itemId)) {
                        detail.setIsDamaged(true);
                        stateService.transitionStatus(itemId, ItemStatus.DAMAGED);
                    } else {
                        detail.setIsDamaged(false);
                        stateService.transitionStatus(itemId, ItemStatus.AVAILABLE);
                    }
                } else {
                    // Item was never returned (lost / missing)
                    detail.setIsReturned(false);
                    detail.setIsDamaged(true);
                    stateService.transitionStatus(itemId, ItemStatus.DAMAGED);
                }
            }
        }

        // --- Settlement Invariant: Trừ tiền phạt hư hỏng từ tiền cọc của khách, hoàn trả số dư cọc còn lại ---
        double totalDeduction = contract.getPenaltyFee() + contract.getCompensationFee();
        String trxRefund = UUID.randomUUID().toString();

        if (contract.getDepositAmount() >= totalDeduction) {
            double refund = contract.getDepositAmount() - totalDeduction;
            contract.setRefundAmount(refund);
            if (totalDeduction > 0) {
                String trxComp = UUID.randomUUID().toString();
                recordTransaction(contract, PaymentType.PENALTY, totalDeduction,
                        "SYS_DEP", "SYS_PENALTY", trxComp);
            }
            if (refund > 0) {
                recordTransaction(contract, PaymentType.REFUND, refund,
                        "SYS_DEP", "CUST_" + contract.getCustomer().getId(), trxRefund);
            }
        } else {
            if (contract.getDepositAmount() > 0) {
                String trxDepPenalty = UUID.randomUUID().toString();
                recordTransaction(contract, PaymentType.PENALTY, contract.getDepositAmount(),
                        "SYS_DEP", "SYS_PENALTY", trxDepPenalty);
            }
            double debt = totalDeduction - contract.getDepositAmount();
            contract.setRefundAmount(0.0);
            recordTransaction(contract, PaymentType.DEBT, debt,
                    "CUST_" + contract.getCustomer().getId(), "SYS_DEBT", trxRefund);
        }

        // --- V2.0 Rule 9: Tính toán hoa hồng sàn dựa trên Merchant Tier (M1: 15%, M2: 10%, M3: 5%, M4: 2%) ---
        String merchantTier = "M1";
        Long merchantId = null;
        if (contract.getDetails() != null && !contract.getDetails().isEmpty()) {
            ContractDetail firstDetail = contract.getDetails().get(0);
            if (firstDetail.getItem() != null && firstDetail.getItem().getProduct() != null 
                    && firstDetail.getItem().getProduct().getMerchant() != null) {
                com.rentalshop.backend.auth.entity.User merchant = firstDetail.getItem().getProduct().getMerchant();
                merchantId = merchant.getId();
                if (merchant.getMerchantTier() != null) {
                    merchantTier = merchant.getMerchantTier().toUpperCase();
                }
            }
        }
        double commissionRate = switch (merchantTier) {
            case "M4" -> 0.02;
            case "M3" -> 0.05;
            case "M2" -> 0.10;
            default -> 0.15;
        };
        double commissionFee = Math.round(contract.getTotalRentFee() * commissionRate);
        double netMerchantPayout = contract.getTotalRentFee() - commissionFee;

        // Record merchant payout and platform commission from escrow rent account
        String merchantAccount = merchantId != null ? "MERCH_" + merchantId : "MERCH_DEFAULT";
        if (netMerchantPayout > 0) {
            String trxPayout = UUID.randomUUID().toString();
            recordTransaction(contract, PaymentType.RENT_PAYOUT, netMerchantPayout,
                    "SYS_RENT", merchantAccount, trxPayout);
        }
        if (commissionFee > 0) {
            String trxComm = UUID.randomUUID().toString();
            recordTransaction(contract, PaymentType.COMMISSION, commissionFee,
                    "SYS_RENT", "SYS_COMMISSION", trxComm);
        }

        log.info("Contract #{} settlement completed. Merchant tier: {}, Commission rate: {}%, Platform commission: {}, Net payout: {}",
                contract.getId(), merchantTier, (commissionRate * 100), commissionFee, netMerchantPayout);

        contract.setStatus(ContractStatus.COMPLETED);
        contract.setEscrowStatus(EscrowStatus.RELEASED);

        return mapToDto(contractRepository.save(contract));
    }

    @Transactional
    public ContractResponse cancelContract(Long id) {
        Contract contract = contractRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hợp đồng"));

        if (contract.getStatus() == ContractStatus.COMPLETED || contract.getStatus() == ContractStatus.CANCELED) {
            throw new BadRequestException("Không thể hủy hợp đồng này");
        }

        LocalDateTime now = LocalDateTime.now();

        if (contract.getStatus() == ContractStatus.PENDING || contract.getStatus() == ContractStatus.PENDING_DEPOSIT || contract.getStatus() == ContractStatus.DRAFT) {
            contract.setStatus(ContractStatus.CANCELED);
            contract.setEscrowStatus(EscrowStatus.RELEASED);
            if (contract.getDetails() != null) {
                for (ContractDetail detail : contract.getDetails()) {
                    stateService.transitionStatus(detail.getItem().getId(), ItemStatus.AVAILABLE);
                }
            }
        } else if (contract.getStatus() == ContractStatus.ACTIVE) {
            contract.setStatus(ContractStatus.CANCELED);

            boolean isBeforeStart = now.isBefore(contract.getStartDate());
            if (isBeforeStart) {
                Duration leadTime = Duration.between(now, contract.getStartDate());
                if (leadTime.toHours() >= 24) {
                    // Hủy trước ngày bắt đầu >= 24h: hoàn 100% tiền thuê + 100% tiền cọc
                    contract.setRefundAmount(contract.getTotalRentFee() + contract.getDepositAmount());
                    if (contract.getTotalRentFee() > 0) {
                        recordTransaction(contract, PaymentType.REFUND, contract.getTotalRentFee(),
                                "SYS_RENT", "CUST_" + contract.getCustomer().getId(), UUID.randomUUID().toString());
                    }
                    if (contract.getDepositAmount() > 0) {
                        recordTransaction(contract, PaymentType.REFUND, contract.getDepositAmount(),
                                "SYS_DEP", "CUST_" + contract.getCustomer().getId(), UUID.randomUUID().toString());
                    }
                } else {
                    // Hủy trong vòng 24h trước khi bắt đầu: hoàn tiền thuê, tịch thu tiền cọc làm phạt
                    contract.setRefundAmount(contract.getTotalRentFee());
                    if (contract.getTotalRentFee() > 0) {
                        recordTransaction(contract, PaymentType.REFUND, contract.getTotalRentFee(),
                                "SYS_RENT", "CUST_" + contract.getCustomer().getId(), UUID.randomUUID().toString());
                    }
                    if (contract.getDepositAmount() > 0) {
                        recordTransaction(contract, PaymentType.PENALTY, contract.getDepositAmount(),
                                "SYS_DEP", "SYS_PENALTY", UUID.randomUUID().toString());
                    }
                }
            } else {
                // Hủy khi hợp đồng đã bắt đầu: Tính tiền thuê pro-rated theo số ngày đã qua
                long totalDays = ChronoUnit.DAYS.between(contract.getStartDate().toLocalDate(), contract.getEndDate().toLocalDate()) + 1;
                if (totalDays <= 0) totalDays = 1;
                long usedDays = ChronoUnit.DAYS.between(contract.getStartDate().toLocalDate(), now.toLocalDate()) + 1;
                usedDays = Math.max(1, Math.min(usedDays, totalDays));

                double dailyRent = contract.getTotalRentFee() / totalDays;
                double usedRent = Math.round(dailyRent * usedDays);
                double unusedRent = Math.max(0.0, contract.getTotalRentFee() - usedRent);

                // Hoàn lại tiền thuê chưa sử dụng
                if (unusedRent > 0) {
                    recordTransaction(contract, PaymentType.REFUND, unusedRent,
                            "SYS_RENT", "CUST_" + contract.getCustomer().getId(), UUID.randomUUID().toString());
                }
                // Hoàn lại tiền cọc
                if (contract.getDepositAmount() > 0) {
                    recordTransaction(contract, PaymentType.REFUND, contract.getDepositAmount(),
                            "SYS_DEP", "CUST_" + contract.getCustomer().getId(), UUID.randomUUID().toString());
                }
                contract.setRefundAmount(unusedRent + contract.getDepositAmount());
            }

            contract.setEscrowStatus(EscrowStatus.RELEASED);

            if (contract.getDetails() != null) {
                for (ContractDetail detail : contract.getDetails()) {
                    detail.setIsReturned(true);
                    detail.setActualReturnDate(now);
                    stateService.transitionStatus(detail.getItem().getId(), ItemStatus.AVAILABLE);
                }
            }
        }

        return mapToDto(contractRepository.save(contract));
    }

    public Page<ContractResponse> getContracts(Pageable pageable) {
        return contractRepository.findAll(pageable).map(this::mapToDto);
    }

    public Page<ContractResponse> getContracts(Long customerId, ContractStatus status, Pageable pageable) {
        return contractRepository.findByCustomerIdAndStatus(customerId, status, pageable).map(this::mapToDto);
    }

    public ContractResponse getContractById(Long id) {
        Contract contract = contractRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hợp đồng"));

        // Authorization check: Admin, Contract Customer, or Contract Merchant
        if (!securityUtils.isAdmin()) {
            User currentUser = securityUtils.getCurrentUser().orElse(null);
            if (currentUser != null) {
                boolean isCustomer = contract.getCustomer() != null &&
                        (currentUser.getEmail() != null && currentUser.getEmail().equalsIgnoreCase(contract.getCustomer().getEmail())
                        || currentUser.getPhone() != null && currentUser.getPhone().equals(contract.getCustomer().getPhone()));

                boolean isMerchant = contract.getDetails() != null && contract.getDetails().stream().anyMatch(d ->
                        d.getItem() != null && d.getItem().getProduct() != null && d.getItem().getProduct().getMerchant() != null
                        && currentUser.getId().equals(d.getItem().getProduct().getMerchant().getId())
                );

                if (!isCustomer && !isMerchant) {
                    throw new BadRequestException("Bạn không có quyền truy cập hợp đồng này");
                }
            }
        }

        return mapToDto(contract);
    }

    @Transactional
    public ContractResponse extendContract(Long id) {
        Contract contract = contractRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hợp đồng"));
                
        if (contract.getStatus() != ContractStatus.ACTIVE) {
            throw new BadRequestException("Hợp đồng không ở trạng thái hoạt động");
        }
        
        contract.setEndDate(contract.getEndDate().plusHours(12));
        return mapToDto(contractRepository.save(contract));
    }

    private ContractResponse mapToDto(Contract contract) {
        Long productId = null;
        String productName = "Thiết bị thuê";
        String productImage = null;

        if (contract.getDetails() != null && !contract.getDetails().isEmpty()) {
            ContractDetail firstDetail = contract.getDetails().get(0);
            if (firstDetail.getItem() != null && firstDetail.getItem().getProduct() != null) {
                productId = firstDetail.getItem().getProduct().getId();
                productName = firstDetail.getItem().getProduct().getName();
                productImage = firstDetail.getItem().getProduct().getThumbnail();
            }
        }

        return ContractResponse.builder()
                .id(contract.getId())
                .customerId(contract.getCustomer().getId())
                .customerName(contract.getCustomer().getFullName())
                .startDate(contract.getStartDate())
                .endDate(contract.getEndDate())
                .totalRentFee(contract.getTotalRentFee())
                .depositAmount(contract.getDepositAmount())
                .penaltyFee(contract.getPenaltyFee())
                .compensationFee(contract.getCompensationFee())
                .paymentMethod(contract.getPaymentMethod())
                .status(contract.getStatus())
                .escrowStatus(contract.getEscrowStatus())
                .manualReturnCode(contract.getManualReturnCode())
                .productId(productId)
                .productName(productName)
                .productImage(productImage)
                .deliveryAddress(contract.getDeliveryAddress())
                .deliveryFee(contract.getDeliveryFee())
                .damageAssessmentNotes(contract.getDamageAssessmentNotes())
                .refundAmount(contract.getRefundAmount())
                .details(contract.getDetails() != null ? contract.getDetails().stream()
                        .map(d -> ContractDetailResponse.builder()
                                .id(d.getId())
                                .itemId(d.getItem().getId())
                                .skuCode(d.getItem().getSkuCode())
                                .actualReturnDate(d.getActualReturnDate())
                                .isReturned(d.getIsReturned())
                                .isDamaged(d.getIsDamaged())
                                .build())
                        .collect(Collectors.toList()) : new ArrayList<>())
                .build();
    }


    /**
     * Records a double-entry transaction (APPEND-ONLY).
     * After recording, validates zero-sum invariant: SUM(debit) - SUM(credit) == 0.
     */
    private void recordTransaction(Contract contract, PaymentType type, Double amount,
                                   String debitAccountId, String creditAccountId, String transactionId) {
        if (amount == null || amount <= 0) return;

        paymentRepository.save(Payment.builder()
                .contract(contract)
                .transactionId(transactionId)
                .accountId(debitAccountId)
                .paymentType(type)
                .debitAmount(amount)
                .creditAmount(0.0)
                .build());

        paymentRepository.save(Payment.builder()
                .contract(contract)
                .transactionId(transactionId)
                .accountId(creditAccountId)
                .paymentType(type)
                .debitAmount(0.0)
                .creditAmount(amount)
                .build());

        // --- V2.0 Rule 1: Enforce zero-sum invariant ---
        paymentRepository.flush();
        Double balance = paymentRepository.getTransactionBalance(transactionId);
        if (balance != null && Math.abs(balance) > 0.001) {
            throw new IllegalStateException(
                    "LEDGER VIOLATION: Transaction " + transactionId + " is not zero-sum. Balance: " + balance);
        }
    }
}
