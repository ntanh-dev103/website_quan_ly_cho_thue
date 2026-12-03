import { create } from 'zustand';
import { categories as mockCategories } from './product.mock';
import type { Category } from './product.types';

interface CategoryStore {
  categories: Category[];
  setCategories: (cats: Category[]) => void;
  addCategory: (cat: Category) => void;
  updateCategory: (id: string, data: Partial<Category>) => void;
  deleteCategory: (id: string) => void;
}

export const useCategoryStore = create<CategoryStore>((set) => ({
  categories: [...mockCategories],
  
  setCategories: (cats) => set({ categories: cats }),
  
  addCategory: (cat) => set((state) => ({
    categories: [...state.categories, cat]
  })),

  updateCategory: (id, data) => set((state) => ({
    categories: state.categories.map((c) => {
      if (c.id === id) return { ...c, ...data };
      if (c.children) {
        return {
          ...c,
          children: c.children.map((child) => child.id === id ? { ...child, ...data } : child),
        };
      }
      return c;
    }),
  })),

  deleteCategory: (id) => set((state) => ({
    categories: state.categories
      .filter((c) => c.id !== id)
      .map((c) => ({
        ...c,
        children: c.children ? c.children.filter((child) => child.id !== id) : [],
      })),
  })),
}));
