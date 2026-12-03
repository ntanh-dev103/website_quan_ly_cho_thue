import { create } from 'zustand';
import { persist } from 'zustand/middleware';
import { toast } from 'sonner';
import { type Product } from '@/entities/product/product.types';

export interface AppliedVoucher {
  code: string;
  type: 'fixed' | 'percent' | 'shipping';
  amount: number;
  title: string;
}

export interface CartItem {
  product: Product;
  days: number;
  addedAt: number;
  startDate?: string;
  endDate?: string;
}

interface GhostCartState {
  items: CartItem[];
  isOpen: boolean;
  lastRemovedItem: CartItem | null;
  /** Voucher phải nằm trong store để không mất khi điều hướng sang /checkout */
  voucher: AppliedVoucher | null;
  setVoucher: (voucher: AppliedVoucher | null) => void;
  addItem: (product: Product, days?: number, startDate?: string, endDate?: string) => void;
  removeItem: (productId: string) => void;
  updateDays: (productId: string, days: number) => void;
  clearCart: () => void;
  undoRemove: () => void;
  setIsOpen: (isOpen: boolean) => void;
  getTotalPrice: () => number;
  getTotalItems: () => number;
}

export const useGhostCartStore = create<GhostCartState>()(
  persist(
    (set, get) => ({
      items: [],
      isOpen: false,
      lastRemovedItem: null,
      voucher: null,

  setVoucher: (voucher) => set({ voucher }),

  addItem: (product: Product, days = 1, startDate?: string, endDate?: string) => {
    const existing = get().items.find((item) => item.product.id === product.id);
    const now = new Date();
    const effectiveStartDate = startDate || now.toISOString();
    const startMs = new Date(effectiveStartDate).getTime();
    const calculatedEndDate = (!isNaN(startMs) && days > 0)
      ? new Date(startMs + days * 86400000).toISOString()
      : (endDate || new Date(now.getTime() + days * 86400000).toISOString());

    if (existing) {
      const newDays = existing.days + days;
      const exStart = existing.startDate || effectiveStartDate;
      const exStartMs = new Date(exStart).getTime();
      const newEnd = !isNaN(exStartMs) 
        ? new Date(exStartMs + newDays * 86400000).toISOString() 
        : calculatedEndDate;

      set((state) => ({
        items: state.items.map((item) =>
          item.product.id === product.id
            ? { ...item, days: newDays, startDate: exStart, endDate: newEnd }
            : item
        ),
      }));
    } else {
      set((state) => ({
        items: [...state.items, { product, days, addedAt: Date.now(), startDate: effectiveStartDate, endDate: calculatedEndDate }],
      }));
    }

    toast.success(`Đã thêm "${product.name}" vào giỏ thuê!`, {
      description: `Thời gian thuê: ${days} ngày`,
      action: {
        label: 'Hoàn tác',
        onClick: () => {
          get().removeItem(product.id);
        },
      },
      duration: 3500,
    });
  },

  removeItem: (productId: string) => {
    const itemToRemove = get().items.find((item) => item.product.id === productId);
    if (!itemToRemove) return;

    set((state) => ({
      items: state.items.filter((item) => item.product.id !== productId),
      lastRemovedItem: itemToRemove,
    }));

    toast.info(`Đã xóa "${itemToRemove.product.name}"`, {
      action: {
        label: 'Khôi phục',
        onClick: () => get().undoRemove(),
      },
    });
  },

  updateDays: (productId: string, days: number) => {
    if (days < 1) return;
    set((state) => ({
      items: state.items.map((item) => {
        if (item.product.id !== productId) return item;
        const start = item.startDate ? new Date(item.startDate) : new Date();
        const startMs = start.getTime();
        const newEndDate = !isNaN(startMs)
          ? new Date(startMs + days * 86400000).toISOString()
          : item.endDate;
        return {
          ...item,
          days,
          startDate: item.startDate || start.toISOString(),
          endDate: newEndDate,
        };
      }),
    }));
  },

  clearCart: () => {
    set({ items: [], voucher: null });
    toast.info('Đã làm trống giỏ đồ thuê');
  },

  undoRemove: () => {
    const lastItem = get().lastRemovedItem;
    if (lastItem) {
      set((state) => ({
        items: [...state.items, lastItem],
        lastRemovedItem: null,
      }));
      toast.success(`Đã khôi phục "${lastItem.product.name}" vào giỏ`);
    }
  },

  setIsOpen: (isOpen: boolean) => set({ isOpen }),

  getTotalPrice: () => {
    return get().items.reduce((total, item) => total + item.product.pricePerDay * item.days, 0);
  },

  getTotalItems: () => {
    return get().items.length;
  },
}),
    {
      name: 'renthub-ghost-cart',
      partialize: (state) => ({ items: state.items, voucher: state.voucher }),
    }
  )
);

