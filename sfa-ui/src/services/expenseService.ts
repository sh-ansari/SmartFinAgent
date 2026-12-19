import type {
  ConfirmationChallengeResponse,
  CreateExpenseRequest,
  ExpenseCategory,
  ExpenseResponse,
  UpdateExpenseRequest,
} from '../types/api';
import { api } from './api';

export interface ExpenseFilters {
  startDate?: string;
  endDate?: string;
  category?: ExpenseCategory | '';
  merchant?: string;
}

export const expenseService = {
  async list(filters: ExpenseFilters = {}): Promise<ExpenseResponse[]> {
    const params: Record<string, string> = {};
    if (filters.startDate && filters.endDate) {
      params.startDate = filters.startDate;
      params.endDate = filters.endDate;
    }
    if (filters.category) {
      params.category = filters.category;
    }
    if (filters.merchant?.trim()) {
      params.merchant = filters.merchant.trim();
    }
    const { data } = await api.get<ExpenseResponse[]>('/api/expenses', { params });
    return data;
  },

  async getById(id: string): Promise<ExpenseResponse> {
    const { data } = await api.get<ExpenseResponse>(`/api/expenses/${id}`);
    return data;
  },

  async create(request: CreateExpenseRequest): Promise<ExpenseResponse> {
    const { data } = await api.post<ExpenseResponse>('/api/expenses', request);
    return data;
  },

  async update(id: string, request: UpdateExpenseRequest): Promise<ExpenseResponse> {
    const { data } = await api.put<ExpenseResponse>(`/api/expenses/${id}`, request);
    return data;
  },

  async requestDelete(id: string): Promise<ConfirmationChallengeResponse> {
    const { data } = await api.delete<ConfirmationChallengeResponse>(`/api/expenses/${id}`);
    return data;
  },
};
