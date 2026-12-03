// ===== Role & Tier Types =====

export type Role = 'GUEST' | 'CUSTOMER' | 'MERCHANT' | 'ADMIN';

export type CustomerTier = 'C1' | 'C2' | 'C3' | 'C4';
export type MerchantTier = 'M1' | 'M2' | 'M3' | 'M4';
export type AdminTier = 'A1';
export type GuestTier = 'G1' | 'G2';

export type Tier = GuestTier | CustomerTier | MerchantTier | AdminTier;

// ===== Tier Hierarchy (higher index = higher tier) =====
export const CUSTOMER_TIER_HIERARCHY: CustomerTier[] = ['C1', 'C2', 'C3', 'C4'];
export const MERCHANT_TIER_HIERARCHY: MerchantTier[] = ['M1', 'M2', 'M3', 'M4'];

// ===== Tier Display Info =====
export interface TierInfo {
  label: string;
  icon: string;
  color: string;
  bgColor: string;
  borderColor: string;
}

export const CUSTOMER_TIER_INFO: Record<CustomerTier, TierInfo> = {
  C1: { label: 'Cơ bản', icon: '🔹', color: 'text-gray-600', bgColor: 'bg-gray-100', borderColor: 'border-gray-300' },
  C2: { label: 'Bạc', icon: '🥈', color: 'text-blue-600', bgColor: 'bg-blue-50', borderColor: 'border-blue-300' },
  C3: { label: 'Vàng', icon: '👑', color: 'text-amber-600', bgColor: 'bg-amber-50', borderColor: 'border-amber-300' },
  C4: { label: 'Kim cương', icon: '💎', color: 'text-violet-600', bgColor: 'bg-violet-50', borderColor: 'border-violet-300' },
};

export const MERCHANT_TIER_INFO: Record<MerchantTier, TierInfo> = {
  M1: { label: 'Cơ bản', icon: '🔹', color: 'text-gray-600', bgColor: 'bg-gray-100', borderColor: 'border-gray-300' },
  M2: { label: 'Bạc', icon: '🥈', color: 'text-blue-600', bgColor: 'bg-blue-50', borderColor: 'border-blue-300' },
  M3: { label: 'Vàng', icon: '👑', color: 'text-amber-600', bgColor: 'bg-amber-50', borderColor: 'border-amber-300' },
  M4: { label: 'Kim cương', icon: '💎', color: 'text-violet-600', bgColor: 'bg-violet-50', borderColor: 'border-violet-300' },
};

// ===== Deposit & Commission Rates =====
export const DEPOSIT_RATES: Record<CustomerTier, number> = {
  C1: 0.40,
  C2: 0.30,
  C3: 0.15,
  C4: 0.00,
};

export const COMMISSION_RATES: Record<MerchantTier, number> = {
  M1: 0.15,
  M2: 0.10,
  M3: 0.05,
  M4: 0.02,
};

// ===== Tier Code Names (Gamification & Badges) =====
export const TIER_CODE_NAMES: Record<CustomerTier | MerchantTier, string> = {
  C1: 'C1 Newbie',
  C2: 'C2 Verified',
  C3: 'C3 VIP',
  C4: 'C4 Enterprise',
  M1: 'M1 Starter',
  M2: 'M2 Pro',
  M3: 'M3 Master',
  M4: 'M4 Enterprise',
};

// ===== User Type =====
export interface User {
  id: string;
  email: string;
  name: string;
  phone?: string;
  avatar?: string;
  address?: string;
  companyName?: string;
  taxCode?: string;
  roles?: Role[];
  customerTier?: CustomerTier;
  merchantTier?: MerchantTier;
  verifiedIdentity?: boolean;
  createdAt: string;
}

// ===== Auth State =====
export interface AuthState {
  role: Role;
  tier: Tier;
  user: User | null;
  isAuthenticated: boolean;
}

// ===== Contract Status =====
export type ContractStatus =
  | 'DRAFT'
  | 'PENDING_DEPOSIT'
  | 'PENDING'
  | 'APPROVED'
  | 'ACTIVE'
  | 'RENTING'
  | 'RETURNED'
  | 'OVERDUE'
  | 'COMPLETED'
  | 'CANCELED'
  | 'CANCELLED';

export const CONTRACT_STATUS_INFO: Record<string, { label: string; color: string; bgColor: string }> = {
  DRAFT: { label: 'Nháp', color: 'text-gray-600', bgColor: 'bg-gray-100' },
  PENDING_DEPOSIT: { label: 'Chờ đặt cọc', color: 'text-amber-700', bgColor: 'bg-amber-100' },
  PENDING: { label: 'Chờ duyệt', color: 'text-amber-700', bgColor: 'bg-amber-100' },
  APPROVED: { label: 'Đã duyệt', color: 'text-teal-700', bgColor: 'bg-teal-100' },
  ACTIVE: { label: 'Đang thuê', color: 'text-emerald-700', bgColor: 'bg-emerald-100' },
  RENTING: { label: 'Đang thuê', color: 'text-emerald-700', bgColor: 'bg-emerald-100' },
  RETURNED: { label: 'Đã trả máy', color: 'text-purple-700', bgColor: 'bg-purple-100' },
  OVERDUE: { label: 'Quá hạn', color: 'text-red-700', bgColor: 'bg-red-100' },
  COMPLETED: { label: 'Hoàn thành', color: 'text-blue-700', bgColor: 'bg-blue-100' },
  CANCELED: { label: 'Đã hủy', color: 'text-slate-600', bgColor: 'bg-slate-100' },
  CANCELLED: { label: 'Đã hủy', color: 'text-slate-600', bgColor: 'bg-slate-100' },
};

// ===== Item Status =====
export type ItemStatus = 'AVAILABLE' | 'RENTED' | 'MAINTENANCE' | 'DAMAGED' | 'RESERVED' | 'RETIRED';

export const ITEM_STATUS_INFO: Record<ItemStatus, { label: string; color: string; bgColor: string }> = {
  AVAILABLE: { label: 'Sẵn sàng', color: 'text-emerald-700', bgColor: 'bg-emerald-100' },
  RENTED: { label: 'Đang cho thuê', color: 'text-blue-700', bgColor: 'bg-blue-100' },
  MAINTENANCE: { label: 'Bảo trì', color: 'text-amber-700', bgColor: 'bg-amber-100' },
  DAMAGED: { label: 'Hư hỏng', color: 'text-rose-700', bgColor: 'bg-rose-100' },
  RESERVED: { label: 'Đã giữ chỗ', color: 'text-indigo-700', bgColor: 'bg-indigo-100' },
  RETIRED: { label: 'Ngừng hoạt động', color: 'text-gray-600', bgColor: 'bg-gray-100' },
};

// ===== Registration Types =====
export interface CustomerRegisterData {
  name: string;
  email: string;
  password: string;
  phone?: string;
  address?: string;
}

export interface MerchantRegisterData {
  companyName: string;
  fullName?: string;
  phone?: string;
  address?: string;
  taxCode: string;
  email: string;
  password: string;
  businessLicense?: File;
}
