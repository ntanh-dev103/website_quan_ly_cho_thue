package com.rentalshop.backend.contract;

import com.rentalshop.backend.auth.entity.Role;
import com.rentalshop.backend.auth.entity.User;
import com.rentalshop.backend.contract.dto.request.DamageAssessmentRequest;
import com.rentalshop.backend.contract.dto.response.ContractResponse;
import com.rentalshop.backend.contract.entity.Contract;
import com.rentalshop.backend.contract.entity.ContractDetail;
import com.rentalshop.backend.contract.entity.Payment;
import com.rentalshop.backend.contract.enums.ContractStatus;
import com.rentalshop.backend.contract.enums.EscrowStatus;
import com.rentalshop.backend.contract.enums.PaymentType;
import com.rentalshop.backend.contract.repository.ContractRepository;
import com.rentalshop.backend.contract.repository.PaymentRepository;
import com.rentalshop.backend.contract.service.PaymentGatewayService;
import com.rentalshop.backend.contract.service.ThirdPartyLogisticsService;
import com.rentalshop.backend.contract.service.impl.ContractServiceImpl;
import com.rentalshop.backend.customer.entity.Customer;
import com.rentalshop.backend.customer.enums.CustomerTier;
import com.rentalshop.backend.customer.repository.CustomerRepository;
import com.rentalshop.backend.product.entity.Product;
import com.rentalshop.backend.product.entity.ProductItem;
import com.rentalshop.backend.product.enums.ItemStatus;
import com.rentalshop.backend.product.repository.ProductItemRepository;
import com.rentalshop.backend.product.repository.ProductRepository;
import com.rentalshop.backend.product.service.ProductItemStateService;
import com.rentalshop.backend.security.SecurityUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Phase 2: Contract Core Domain, Cancellation & Ledger Accounting Verification")
public class ContractDomainVerificationTest {

    @Mock private ContractRepository contractRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private ProductItemRepository productItemRepository;
    @Mock private ProductRepository productRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private ProductItemStateService stateService;
    @Mock private ThirdPartyLogisticsService logisticsService;
    @Mock private PaymentGatewayService paymentGatewayService;
    @Mock private SecurityUtils securityUtils;

    @InjectMocks
    private ContractServiceImpl contractService;

    private Customer testCustomer;
    private User testMerchant;
    private Product testProduct;
    private ProductItem testItem;

    @BeforeEach
    void setUp() {
        testCustomer = Customer.builder()
                .id(101L)
                .fullName("Nguyen Van A")
                .email("custA@demo.com")
                .tier(CustomerTier.STANDARD)
                .build();

        testMerchant = User.builder()
                .id(202L)
                .username("merchant_pro")
                .role(Role.MERCHANT)
                .merchantTier("M2") // 10% commission
                .build();

        testProduct = Product.builder()
                .id(1L)
                .name("Sony A7IV")
                .merchant(testMerchant)
                .rentPrice(200000.0)
                .depositPrice(1000000.0)
                .build();

        testItem = ProductItem.builder()
                .id(501L)
                .product(testProduct)
                .skuCode("SKU-SONY-001")
                .status(ItemStatus.RENTED)
                .build();
    }

    @Test
    @DisplayName("2.1 Cancel Contract: >= 24h lead time grants 100% refund of rent & deposit")
    void testCancelContractMoreThan24HoursAhead() {
        LocalDateTime start = LocalDateTime.now().plusDays(3);
        LocalDateTime end = LocalDateTime.now().plusDays(6);

        Contract contract = Contract.builder()
                .id(1L)
                .customer(testCustomer)
                .status(ContractStatus.ACTIVE)
                .escrowStatus(EscrowStatus.HELD)
                .startDate(start)
                .endDate(end)
                .totalRentFee(600000.0)
                .depositAmount(400000.0)
                .details(new ArrayList<>(List.of(ContractDetail.builder().item(testItem).isReturned(false).build())))
                .build();

        when(contractRepository.findById(1L)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any(Contract.class))).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.cancelContract(1L);

        assertEquals(ContractStatus.CANCELED, response.getStatus());
        assertEquals(EscrowStatus.RELEASED, response.getEscrowStatus());
        assertEquals(1000000.0, response.getRefundAmount());

        ArgumentCaptor<Payment> paymentCaptor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, atLeast(2)).save(paymentCaptor.capture());

        List<Payment> payments = paymentCaptor.getAllValues();
        // Check rent refund from SYS_RENT
        assertTrue(payments.stream().anyMatch(p -> "SYS_RENT".equals(p.getAccountId()) && p.getDebitAmount().equals(600000.0)));
        // Check deposit refund from SYS_DEP
        assertTrue(payments.stream().anyMatch(p -> "SYS_DEP".equals(p.getAccountId()) && p.getDebitAmount().equals(400000.0)));
    }

    @Test
    @DisplayName("2.1 Cancel Contract: < 24h lead time forfeits deposit to SYS_PENALTY")
    void testCancelContractLessThan24HoursAhead() {
        LocalDateTime start = LocalDateTime.now().plusHours(4); // Only 4 hours ahead
        LocalDateTime end = LocalDateTime.now().plusDays(3);

        Contract contract = Contract.builder()
                .id(2L)
                .customer(testCustomer)
                .status(ContractStatus.ACTIVE)
                .escrowStatus(EscrowStatus.HELD)
                .startDate(start)
                .endDate(end)
                .totalRentFee(600000.0)
                .depositAmount(400000.0)
                .details(new ArrayList<>(List.of(ContractDetail.builder().item(testItem).isReturned(false).build())))
                .build();

        when(contractRepository.findById(2L)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any(Contract.class))).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.cancelContract(2L);

        assertEquals(ContractStatus.CANCELED, response.getStatus());
        assertEquals(600000.0, response.getRefundAmount()); // Only rent is refunded

        ArgumentCaptor<Payment> paymentCaptor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, atLeast(2)).save(paymentCaptor.capture());

        List<Payment> payments = paymentCaptor.getAllValues();
        // Rent refunded from SYS_RENT
        assertTrue(payments.stream().anyMatch(p -> "SYS_RENT".equals(p.getAccountId()) && p.getDebitAmount().equals(600000.0)));
        // Deposit debited from SYS_DEP and credited to SYS_PENALTY
        assertTrue(payments.stream().anyMatch(p -> "SYS_DEP".equals(p.getAccountId()) && p.getDebitAmount().equals(400000.0)));
        assertTrue(payments.stream().anyMatch(p -> "SYS_PENALTY".equals(p.getAccountId()) && p.getCreditAmount().equals(400000.0)));
    }

    @Test
    @DisplayName("2.2 Assess Damage: Deducts penalty from SYS_DEP, refunds remainder, and pays merchant M2 tier")
    void testAssessDamageWithDepositRemainderAndMerchantPayout() {
        Contract contract = Contract.builder()
                .id(3L)
                .customer(testCustomer)
                .status(ContractStatus.RETURNED)
                .escrowStatus(EscrowStatus.HELD)
                .startDate(LocalDateTime.now().minusDays(5))
                .endDate(LocalDateTime.now().minusDays(1))
                .totalRentFee(800000.0)
                .depositAmount(1000000.0)
                .penaltyFee(0.0)
                .compensationFee(0.0)
                .details(new ArrayList<>(List.of(
                        ContractDetail.builder().item(testItem).isReturned(true).isDamaged(false).build()
                )))
                .build();

        when(contractRepository.findById(3L)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any(Contract.class))).thenAnswer(i -> i.getArgument(0));

        DamageAssessmentRequest request = new DamageAssessmentRequest();
        request.setCompensationFee(300000.0); // 300k damage
        request.setNotes("Scratched lens front element");
        request.setDamagedItemIds(List.of(501L));

        ContractResponse response = contractService.assessDamage(3L, request);

        assertEquals(ContractStatus.COMPLETED, response.getStatus());
        assertEquals(EscrowStatus.RELEASED, response.getEscrowStatus());
        // 1 day late penalty (5% of 800,000 = 40,000) + 300,000 damage = 340,000 total deduction
        // Deposit 1,000,000 - 340,000 deduction = 660,000 refund
        assertEquals(660000.0, response.getRefundAmount());

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, atLeast(4)).save(captor.capture());

        List<Payment> list = captor.getAllValues();
        // Penalty: SYS_DEP -> SYS_PENALTY (340,000 total deduction: 40k late fee + 300k damage)
        assertTrue(list.stream().anyMatch(p -> "SYS_DEP".equals(p.getAccountId()) && p.getDebitAmount().equals(340000.0)));
        assertTrue(list.stream().anyMatch(p -> "SYS_PENALTY".equals(p.getAccountId()) && p.getCreditAmount().equals(340000.0)));

        // Refund: SYS_DEP -> CUST_101 (660,000)
        assertTrue(list.stream().anyMatch(p -> "SYS_DEP".equals(p.getAccountId()) && p.getDebitAmount().equals(660000.0)));
        assertTrue(list.stream().anyMatch(p -> "CUST_101".equals(p.getAccountId()) && p.getCreditAmount().equals(660000.0)));

        // Merchant M2 tier: 10% commission on 800k rent = 80k commission, 720k net payout
        // SYS_RENT -> MERCH_202 (720,000)
        assertTrue(list.stream().anyMatch(p -> "MERCH_202".equals(p.getAccountId()) && p.getCreditAmount().equals(720000.0)));
        // SYS_RENT -> SYS_COMMISSION (80,000)
        assertTrue(list.stream().anyMatch(p -> "SYS_COMMISSION".equals(p.getAccountId()) && p.getCreditAmount().equals(80000.0)));
    }

    @Test
    @DisplayName("2.2 Assess Damage: When damage exceeds deposit, forfeits deposit and records CUST debt")
    void testAssessDamageExcessDamageRecordsDebt() {
        Contract contract = Contract.builder()
                .id(4L)
                .customer(testCustomer)
                .status(ContractStatus.RETURNED)
                .escrowStatus(EscrowStatus.HELD)
                .startDate(LocalDateTime.now().minusDays(3))
                .endDate(LocalDateTime.now())
                .totalRentFee(600000.0)
                .depositAmount(400000.0)
                .penaltyFee(0.0)
                .compensationFee(0.0)
                .details(new ArrayList<>(List.of(
                        ContractDetail.builder().item(testItem).isReturned(true).isDamaged(false).build()
                )))
                .build();

        when(contractRepository.findById(4L)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any(Contract.class))).thenAnswer(i -> i.getArgument(0));

        DamageAssessmentRequest request = new DamageAssessmentRequest();
        request.setCompensationFee(700000.0); // 700k damage exceeds 400k deposit by 300k
        request.setDamagedItemIds(List.of(501L));

        ContractResponse response = contractService.assessDamage(4L, request);

        assertEquals(0.0, response.getRefundAmount());

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, atLeast(4)).save(captor.capture());

        List<Payment> list = captor.getAllValues();
        // Deposit forfeited: SYS_DEP -> SYS_PENALTY (400,000)
        assertTrue(list.stream().anyMatch(p -> "SYS_DEP".equals(p.getAccountId()) && p.getDebitAmount().equals(400000.0)));
        // Debt: CUST_101 -> SYS_DEBT (300,000)
        assertTrue(list.stream().anyMatch(p -> "CUST_101".equals(p.getAccountId()) && p.getDebitAmount().equals(300000.0)));
        assertTrue(list.stream().anyMatch(p -> "SYS_DEBT".equals(p.getAccountId()) && p.getCreditAmount().equals(300000.0)));
    }
}
