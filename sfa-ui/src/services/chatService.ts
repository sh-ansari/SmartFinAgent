import type { ChatRequest, ChatResponse } from '../types/api';
import { api } from './api';

export const chatService = {
  async sendMessage(request: ChatRequest): Promise<ChatResponse> {
    const { data } = await api.post<ChatResponse>('/api/chat', request);
    return data;
  },
};
