import { AlertTriangle } from 'lucide-react';
import type { ConfirmationChallengeResponse } from '../../types/api';
import { formatDateTime } from '../../utils/format';
import { Button } from '../ui/Button';

interface ConfirmDeleteModalProps {
  challenge: ConfirmationChallengeResponse;
  submitting: boolean;
  error: string | null;
  onConfirm: () => void;
  onCancel: () => void;
}

export function ConfirmDeleteModal({
  challenge,
  submitting,
  error,
  onConfirm,
  onCancel,
}: ConfirmDeleteModalProps) {
  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-[2px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="confirm-delete-title"
    >
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl dark:border-slate-700 dark:bg-slate-900">
        <div className="flex items-start gap-3">
          <div className="rounded-full bg-rose-100 p-2 text-rose-600 dark:bg-rose-500/20 dark:text-rose-400">
            <AlertTriangle className="h-5 w-5" />
          </div>
          <div className="min-w-0 flex-1">
            <h3 id="confirm-delete-title" className="text-base font-semibold text-slate-900 dark:text-slate-100">
              Confirm Expense Deletion
            </h3>
            <p className="mt-1 text-sm text-slate-600 dark:text-slate-400">
              This action permanently deletes the record after server verification.
            </p>
          </div>
        </div>

        <div className="mt-4 rounded-xl border border-slate-200 bg-slate-50 p-3.5 text-sm text-slate-800 dark:border-slate-700 dark:bg-slate-800/80 dark:text-slate-100">
          <p className="font-medium break-words">{challenge.summary}</p>
          <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
            Expires: {formatDateTime(challenge.expiresAt)}
          </p>
        </div>

        {error && (
          <p
            role="alert"
            className="mt-3 rounded-xl bg-rose-50 px-3 py-2 text-xs text-rose-700 dark:bg-rose-500/15 dark:text-rose-300"
          >
            {error}
          </p>
        )}

        <div className="mt-5 flex justify-end gap-2">
          <Button variant="outline" onClick={onCancel} disabled={submitting}>
            Cancel
          </Button>
          <Button variant="danger" onClick={onConfirm} disabled={submitting}>
            {submitting ? 'Deleting...' : 'Confirm Delete'}
          </Button>
        </div>
      </div>
    </div>
  );
}
