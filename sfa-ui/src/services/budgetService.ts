import type {
  BudgetAlertsCheckResponse,
  BudgetResponse,
  BudgetUtilizationResponse,
  CreateBudgetRequest,
  UpdateBudgetRequest,
} from '../types/api';
import { api } from './api';

export const budgetService = {
  async list(year?: number, month?: number): Promise<BudgetResponse[]> {
    const params: Record<string, number> = {};
    if (year !== undefined && month !== undefined) {
      params.year = year;
      params.month = month;
    }
    const { data } = await api.get<BudgetResponse[]>('/api/budgets', { params });
    return data;
  },

  async create(request: CreateBudgetRequest): Promise<BudgetResponse> {
    const { data } = await api.post<BudgetResponse>('/api/budgets', request);
    return data;
  },

  async update(id: string, request: UpdateBudgetRequest): Promise<BudgetResponse> {
    const { data } = await api.put<BudgetResponse>(`/api/budgets/${id}`, request);
    return data;
  },

  async getUtilization(year?: number, month?: number): Promise<BudgetUtilizationResponse[]> {
    const params: Record<string, number> = {};
    if (year !== undefined && month !== undefined) {
      params.year = year;
      params.month = month;
    }
    const { data } = await api.get<BudgetUtilizationResponse[]>('/api/budgets/utilization', { params });
    return data;
  },

  async checkAlerts(year?: number, month?: number): Promise<BudgetAlertsCheckResponse> {
    const params: Record<string, number> = {};
    if (year !== undefined && month !== undefined) {
      params.year = year;
      params.month = month;
    }
    const { data } = await api.post<BudgetAlertsCheckResponse>('/api/budgets/alerts/check', null, { params });
    return data;
  },
};
