import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { ConfirmDeleteModal } from '../components/expenses/ConfirmDeleteModal';
import type { ConfirmationChallengeResponse } from '../types/api';

describe('ConfirmDeleteModal', () => {
  const challenge: ConfirmationChallengeResponse = {
    confirmationId: 'conf-123',
    confirmationToken: 'SECRET-TOKEN-DO-NOT-RENDER',
    operationType: 'DELETE_EXPENSE',
    transactionId: 'exp-456',
    summary: 'Delete expense: INR 500.00 | Swiggy | FOOD | 2026-12-19',
    status: 'PENDING',
    expiresAt: '2026-12-20T00:05:00Z',
  };

  it('displays summary without rendering raw token and invokes callbacks', () => {
    const onConfirm = vi.fn();
    const onCancel = vi.fn();

    render(
      <ConfirmDeleteModal
        challenge={challenge}
        submitting={false}
        error={null}
        onConfirm={onConfirm}
        onCancel={onCancel}
      />
    );

    expect(screen.getByText(challenge.summary)).toBeInTheDocument();
    expect(document.body.textContent).not.toContain('SECRET-TOKEN-DO-NOT-RENDER');

    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(onCancel).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: 'Confirm Delete' }));
    expect(onConfirm).toHaveBeenCalledTimes(1);
  });

  it('displays server error message and disables buttons when submitting', () => {
    render(
      <ConfirmDeleteModal
        challenge={challenge}
        submitting={true}
        error="Confirmation has expired"
        onConfirm={vi.fn()}
        onCancel={vi.fn()}
      />
    );

    expect(screen.getByRole('alert')).toHaveTextContent('Confirmation has expired');
    expect(screen.getByRole('button', { name: 'Deleting...' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Cancel' })).toBeDisabled();
  });
});
