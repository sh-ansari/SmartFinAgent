import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { Chat } from '../pages/Chat';
import { chatService } from '../services/chatService';
import { confirmationService } from '../services/confirmationService';

vi.mock('../services/chatService', () => ({
  chatService: {
    sendMessage: vi.fn(),
  },
}));

vi.mock('../services/confirmationService', () => ({
  confirmationService: {
    getPending: vi.fn(),
  },
}));

describe('Chat page', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('shows pending confirmation banner, sends message, and displays backend reply', async () => {
    vi.mocked(confirmationService.getPending).mockResolvedValue([
      {
        confirmationId: 'c1',
        operationType: 'DELETE_EXPENSE',
        transactionId: 'e1',
        summary: 'Delete expense INR 500',
        status: 'PENDING',
        expiresAt: '2026-12-20T01:00:00Z',
      },
    ]);
    vi.mocked(chatService.sendMessage).mockResolvedValue({
      conversationId: 'conv-1',
      reply: 'Recorded ₹500.00 at Swiggy.',
      model: 'gemini-3.5-flash-lite',
      timestamp: '2026-12-20T00:30:00Z',
    });

    render(
      <MemoryRouter>
        <Chat />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('1 pending deletion confirmation');
    });

    fireEvent.change(screen.getByPlaceholderText(/Ask about your spending/i), {
      target: { value: 'I spent 500 on Swiggy' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));

    await waitFor(() => {
      expect(screen.getByText('Recorded ₹500.00 at Swiggy.')).toBeInTheDocument();
    });
  });

  it('renders error bubble when AI service fails', async () => {
    vi.mocked(confirmationService.getPending).mockResolvedValue([]);
    vi.mocked(chatService.sendMessage).mockRejectedValue(new Error('AI assistant unavailable'));

    render(
      <MemoryRouter>
        <Chat />
      </MemoryRouter>
    );

    fireEvent.change(screen.getByPlaceholderText(/Ask about your spending/i), {
      target: { value: 'Hello' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));

    await waitFor(() => {
      expect(screen.getByText('AI assistant unavailable')).toBeInTheDocument();
    });
  });
});
