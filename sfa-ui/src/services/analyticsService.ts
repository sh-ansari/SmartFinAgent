import type { MonthlySummaryResponse, TopCategoriesResponse } from '../types/api';
import { api } from './api';

export const analyticsService = {
  async getMonthlySummary(year?: number, month?: number, currency = 'INR'): Promise<MonthlySummaryResponse> {
    const params: Record<string, string | number> = { currency };
    if (year !== undefined && month !== undefined) {
      params.year = year;
      params.month = month;
    }
    const { data } = await api.get<MonthlySummaryResponse>('/api/analytics/monthly', { params });
    return data;
  },

  async getTopCategories(
    year?: number,
    month?: number,
    limit = 5,
    currency = 'INR'
  ): Promise<TopCategoriesResponse> {
    const params: Record<string, string | number> = { limit, currency };
    if (year !== undefined && month !== undefined) {
      params.year = year;
      params.month = month;
    }
    const { data } = await api.get<TopCategoriesResponse>('/api/analytics/categories', { params });
    return data;
  },
};
