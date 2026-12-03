import { create } from 'zustand';
import { persist } from 'zustand/middleware';
import type { TransactionLedgerEntry } from '@/features/account/account.types';
import { mockTransactions } from '@/features/account/account.mock';

interface WalletState {
  availableBalance: number;
  escrowBalance: number;
  transactions: TransactionLedgerEntry[];
  withdraw: (amount: number, description?: string) => void;
  deposit: (amount: number, description?: string) => void;
  refund: (amount: number, description?: string) => void;
  resetWallet: () => void;
}

export const useWalletStore = create<WalletState>()(
  persist(
    (set, get) => ({
      availableBalance: 15850000,
      escrowBalance: 8500000,
      transactions: [...mockTransactions],

      withdraw: (amount: number, description = 'Rút tiền về tài khoản ngân hàng liên kết') => {
        const currentBalance = get().availableBalance;
        const newBalance = Math.max(0, currentBalance - amount);
        const newTx: TransactionLedgerEntry = {
          id: `tx-${Date.now()}`,
          date: 'Vừa xong',
          code: `TX-${Math.floor(100000 + Math.random() * 900000)}`,
          description,
          type: 'DEBIT',
          amount,
          balanceAfter: newBalance,
          category: 'WITHDRAW',
          status: 'COMPLETED',
        };
        set({
          availableBalance: newBalance,
          transactions: [newTx, ...get().transactions],
        });
      },

      deposit: (amount: number, description = 'Nạp tiền vào ví số dư') => {
        const newBalance = get().availableBalance + amount;
        const newTx: TransactionLedgerEntry = {
          id: `tx-${Date.now()}`,
          date: 'Vừa xong',
          code: `TX-${Math.floor(100000 + Math.random() * 900000)}`,
          description,
          type: 'CREDIT',
          amount,
          balanceAfter: newBalance,
          category: 'DEPOSIT',
          status: 'COMPLETED',
        };
        set({
          availableBalance: newBalance,
          transactions: [newTx, ...get().transactions],
        });
      },

      refund: (amount: number, description = 'Hoàn cọc hợp đồng thuê') => {
        const newBalance = get().availableBalance + amount;
        const newEscrow = Math.max(0, get().escrowBalance - amount);
        const newTx: TransactionLedgerEntry = {
          id: `tx-${Date.now()}`,
          date: 'Vừa xong',
          code: `TX-${Math.floor(100000 + Math.random() * 900000)}`,
          description,
          type: 'CREDIT',
          amount,
          balanceAfter: newBalance,
          category: 'REFUND',
          status: 'COMPLETED',
        };
        set({
          availableBalance: newBalance,
          escrowBalance: newEscrow,
          transactions: [newTx, ...get().transactions],
        });
      },

      resetWallet: () => {
        set({
          availableBalance: 0,
          escrowBalance: 0,
          transactions: [],
        });
      },
    }),
    {
      name: 'rental-wallet-storage',
    }
  )
);

