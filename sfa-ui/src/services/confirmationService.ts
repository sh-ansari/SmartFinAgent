import type {
  ConfirmationChallengeResponse,
  ConfirmationExecutionResponse,
  ConfirmationSummaryResponse,
} from '../types/api';
import { api } from './api';

export const confirmationService = {
  async getPending(): Promise<ConfirmationSummaryResponse[]> {
    const { data } = await api.get<ConfirmationSummaryResponse[]>('/api/confirmations/pending');
    return data;
  },

  async requestExpenseDeletion(expenseId: string): Promise<ConfirmationChallengeResponse> {
    const { data } = await api.post<ConfirmationChallengeResponse>(`/api/confirmations/expenses/${expenseId}`);
    return data;
  },

  async confirm(confirmationId: string, confirmationToken: string): Promise<ConfirmationExecutionResponse> {
    const { data } = await api.post<ConfirmationExecutionResponse>(`/api/confirmations/${confirmationId}`, {
      confirmationToken,
    });
    return data;
  },

  async cancel(confirmationId: string): Promise<ConfirmationSummaryResponse> {
    const { data } = await api.post<ConfirmationSummaryResponse>(`/api/confirmations/${confirmationId}/cancel`);
    return data;
  },
};
