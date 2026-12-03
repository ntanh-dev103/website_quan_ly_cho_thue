import axiosClient from './axiosClient';
import type { ContractStatus } from '@/entities/contract/contract.types';


export interface CreateContractReq {
  customerId?: number | string;
  productId?: number | string;
  quantity?: number;
  itemIds?: number[];
  startDate: string;
  endDate: string;
  paymentMethod: string;
  deliveryAddress?: string;
  deliveryFee?: number;
  customerTier?: string;
  note?: string;
}

export interface DamageAssessmentReq {
  returnedItemIds?: number[];
  damagedItemIds?: number[];
  compensationFee?: number;
  notes?: string;
  actualReturnDate?: string;
}

export interface ContractResponseDto {
  id: number | string;
  customerId: number;
  customerName: string;
  startDate: string;
  endDate: string;
  totalRentFee: number;
  depositAmount: number;
  penaltyFee: number;
  compensationFee: number;
  paymentMethod: string;
  status: ContractStatus;
  escrowStatus: string;
  manualReturnCode?: string;
  productId?: number;
  productName?: string;
  productImage?: string;
  deliveryAddress?: string;
  deliveryFee?: number;
  damageAssessmentNotes?: string;
  refundAmount?: number;
  details?: Array<{
    id: number;
    itemId: number;
    skuCode: string;
    actualReturnDate?: string;
    isReturned: boolean;
    isDamaged: boolean;
  }>;
}

export const contractApi = {
  // Không nuốt lỗi: nếu backend từ chối thì UI phải biết, không được báo thành công giả
  createContract: async (req: CreateContractReq, idempotencyKey?: string): Promise<ContractResponseDto> => {
    let cleanProductId: number | undefined = undefined;
    if (typeof req.productId === 'number') {
      cleanProductId = req.productId;
    } else if (typeof req.productId === 'string') {
      const match = req.productId.match(/\d+/);
      if (match) {
        cleanProductId = parseInt(match[0], 10);
      }
    }

    const payload = {
      ...req,
      productId: cleanProductId ?? req.productId,
    };

    const key = idempotencyKey || (typeof crypto !== 'undefined' && crypto.randomUUID ? crypto.randomUUID() : undefined);
    const headers = key ? { 'Idempotency-Key': key } : undefined;
    const res = await axiosClient.post('/contracts', payload, { headers });
    return res.data?.data ?? res.data;
  },

  depositContract: async (id: number | string): Promise<ContractResponseDto> => {
    const res = await axiosClient.put(`/contracts/${id}/deposit`);
    return res.data?.data ?? res.data;
  },

  handoverContract: async (id: number | string): Promise<ContractResponseDto> => {
    const res = await axiosClient.put(`/contracts/${id}/handover`);
    return res.data?.data ?? res.data;
  },

  returnItems: async (id: number | string, req: { actualReturnDate?: string }): Promise<ContractResponseDto> => {
    const res = await axiosClient.post(`/contracts/${id}/return-items`, req);
    return res.data?.data ?? res.data;
  },

  assessDamage: async (id: number | string, req: DamageAssessmentReq): Promise<ContractResponseDto> => {
    const res = await axiosClient.post(`/contracts/${id}/damage-assessment`, req);
    return res.data?.data ?? res.data;
  },

  getContracts: async (params?: { customerId?: number; status?: string; page?: number; size?: number }) => {
    const res = await axiosClient.get('/contracts', { params });
    return res.data?.data ?? res.data;
  },

  getContractById: async (id: number | string): Promise<ContractResponseDto> => {
    const res = await axiosClient.get(`/contracts/${id}`);
    return res.data?.data ?? res.data;
  },

  cancelContract: async (id: number | string): Promise<ContractResponseDto> => {
    const res = await axiosClient.put(`/contracts/${id}/cancel`);
    return res.data?.data ?? res.data;
  },
};
