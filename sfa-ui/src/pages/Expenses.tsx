import { Pencil, Plus, Trash2 } from 'lucide-react';
import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { ConfirmDeleteModal } from '../components/expenses/ConfirmDeleteModal';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardContent, CardHeader, CardTitle } from '../components/ui/Card';
import { Input, Select } from '../components/ui/Input';
import { EmptyState, ErrorBanner, LoadingState } from '../components/ui/StateNotice';
import { extractApiErrorMessage } from '../services/api';
import { confirmationService } from '../services/confirmationService';
import { expenseService } from '../services/expenseService';
import {
  EXPENSE_CATEGORIES,
  type ConfirmationChallengeResponse,
  type ExpenseCategory,
  type ExpenseResponse,
} from '../types/api';
import { formatCategory, formatCurrency } from '../utils/format';

export function Expenses() {
  const [expenses, setExpenses] = useState<ExpenseResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  // Filters
  const [filterCategory, setFilterCategory] = useState<ExpenseCategory | ''>('');
  const [filterMerchant, setFilterMerchant] = useState('');
  const [filterStart, setFilterStart] = useState('');
  const [filterEnd, setFilterEnd] = useState('');

  // Form (create / edit)
  const [editingId, setEditingId] = useState<string | null>(null);
  const [amount, setAmount] = useState('');
  const [category, setCategory] = useState<ExpenseCategory>('FOOD');
  const [merchant, setMerchant] = useState('');
  const [description, setDescription] = useState('');
  const [expenseDate, setExpenseDate] = useState('');
  const [submitting, setSubmitting] = useState(false);

  // Delete confirmation modal
  const [challenge, setChallenge] = useState<ConfirmationChallengeResponse | null>(null);
  const [confirmBusy, setConfirmBusy] = useState(false);
  const [confirmError, setConfirmError] = useState<string | null>(null);

  const loadExpenses = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await expenseService.list({
        category: filterCategory,
        merchant: filterMerchant,
        startDate: filterStart || undefined,
        endDate: filterEnd || undefined,
      });
      setExpenses(data);
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Unable to load expenses.'));
    } finally {
      setLoading(false);
    }
  }, [filterCategory, filterMerchant, filterStart, filterEnd]);

  useEffect(() => {
    void loadExpenses();
  }, [loadExpenses]);

  function resetForm() {
    setEditingId(null);
    setAmount('');
    setCategory('FOOD');
    setMerchant('');
    setDescription('');
    setExpenseDate('');
  }

  function startEdit(e: ExpenseResponse) {
    setEditingId(e.id);
    setAmount(String(e.amount));
    setCategory(e.category);
    setMerchant(e.merchant ?? '');
    setDescription(e.description ?? '');
    setExpenseDate(e.expenseDate);
    setFeedback(null);
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setFeedback(null);
    setSubmitting(true);
    try {
      const numericAmount = Number(amount);
      if (editingId) {
        await expenseService.update(editingId, {
          amount: numericAmount,
          category,
          merchant: merchant.trim() || undefined,
          description: description.trim() || undefined,
          expenseDate,
        });
        setFeedback('Expense updated successfully.');
      } else {
        await expenseService.create({
          amount: numericAmount,
          category,
          merchant: merchant.trim() || undefined,
          description: description.trim() || undefined,
          expenseDate: expenseDate || undefined,
        });
        setFeedback('Expense added successfully.');
      }
      resetForm();
      await loadExpenses();
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Unable to save expense.'));
    } finally {
      setSubmitting(false);
    }
  }

  async function handleRequestDelete(id: string) {
    setConfirmError(null);
    setFeedback(null);
    try {
      const nextChallenge = await expenseService.requestDelete(id);
      setChallenge(nextChallenge);
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Unable to request deletion confirmation.'));
    }
  }

  async function handleConfirmDelete() {
    if (!challenge) return;
    setConfirmBusy(true);
    setConfirmError(null);
    try {
      await confirmationService.confirm(challenge.confirmationId, challenge.confirmationToken);
      setChallenge(null);
      setFeedback('Expense deleted after server confirmation.');
      await loadExpenses();
    } catch (err) {
      setConfirmError(extractApiErrorMessage(err, 'Deletion confirmation failed.'));
    } finally {
      setConfirmBusy(false);
    }
  }

  async function handleCancelDelete() {
    if (challenge) {
      try {
        await confirmationService.cancel(challenge.confirmationId);
      } catch {
        // Ignore cancel failure and close dialog cleanly
      }
    }
    setChallenge(null);
    setConfirmError(null);
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Expenses</h1>
        <p className="text-sm text-slate-500 dark:text-slate-400">Add, filter, edit, and safely delete transactions with server confirmation.</p>
      </div>

      {error && <ErrorBanner message={error} onRetry={loadExpenses} />}
      {feedback && (
        <div className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-2.5 text-sm text-emerald-800 dark:border-emerald-500/30 dark:bg-emerald-500/10 dark:text-emerald-200">
          {feedback}
        </div>
      )}

      <Card>
        <CardHeader>
          <CardTitle>{editingId ? 'Edit Expense' : 'Add Expense'}</CardTitle>
          {editingId && (
            <Button variant="ghost" size="sm" onClick={resetForm}>
              Cancel edit
            </Button>
          )}
        </CardHeader>
        <CardContent>
          <form onSubmit={handleSubmit} className="grid gap-3 sm:grid-cols-2 lg:grid-cols-6">
            <Input
              type="number"
              step="0.01"
              min="0.01"
              required
              placeholder="Amount (INR)"
              value={amount}
              onChange={(e) => setAmount(e.target.value)}
            />
            <Select value={category} onChange={(e) => setCategory(e.target.value as ExpenseCategory)}>
              {EXPENSE_CATEGORIES.map((c) => (
                <option key={c} value={c}>
                  {formatCategory(c)}
                </option>
              ))}
            </Select>
            <Input
              placeholder="Merchant"
              maxLength={150}
              value={merchant}
              onChange={(e) => setMerchant(e.target.value)}
            />
            <Input
              placeholder="Description"
              maxLength={500}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
            />
            <Input
              type="date"
              required={editingId !== null}
              value={expenseDate}
              onChange={(e) => setExpenseDate(e.target.value)}
            />
            <Button type="submit" disabled={submitting}>
              <Plus className="h-4 w-4" />
              {submitting ? 'Saving...' : editingId ? 'Update' : 'Add'}
            </Button>
          </form>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>History</CardTitle>
          <div className="flex flex-wrap gap-2">
            <Select
              className="h-9 w-36"
              value={filterCategory}
              onChange={(e) => setFilterCategory(e.target.value as ExpenseCategory | '')}
              aria-label="Filter by category"
            >
              <option value="">All categories</option>
              {EXPENSE_CATEGORIES.map((c) => (
                <option key={c} value={c}>
                  {formatCategory(c)}
                </option>
              ))}
            </Select>
            <Input
              className="h-9 w-40"
              placeholder="Search merchant..."
              value={filterMerchant}
              onChange={(e) => setFilterMerchant(e.target.value)}
            />
            <Input
              className="h-9 w-36"
              type="date"
              aria-label="Start date"
              value={filterStart}
              onChange={(e) => setFilterStart(e.target.value)}
            />
            <Input
              className="h-9 w-36"
              type="date"
              aria-label="End date"
              value={filterEnd}
              onChange={(e) => setFilterEnd(e.target.value)}
            />
          </div>
        </CardHeader>
        <CardContent>
          {loading ? (
            <LoadingState message="Loading expenses..." />
          ) : expenses.length === 0 ? (
            <EmptyState title="No matching expenses" description="Try adjusting your filters or add a new expense above." />
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-100 text-[11px] font-semibold uppercase tracking-wider text-slate-400 dark:border-slate-800 dark:text-slate-500">
                  <tr>
                    <th className="py-2 pr-4">Date</th>
                    <th className="py-2 pr-4">Merchant</th>
                    <th className="py-2 pr-4">Description</th>
                    <th className="py-2 pr-4">Category</th>
                    <th className="py-2 pr-4 text-right">Amount</th>
                    <th className="py-2 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                  {expenses.map((e) => (
                    <tr key={e.id} className="transition-colors hover:bg-slate-50/80 dark:hover:bg-slate-800/50">
                      <td className="py-3 pr-4 tabular-nums text-slate-500 dark:text-slate-400">{e.expenseDate}</td>
                      <td className="py-3 pr-4 font-semibold text-slate-900 dark:text-slate-100">{e.merchant ?? '—'}</td>
                      <td className="py-3 pr-4 text-slate-500 dark:text-slate-400">{e.description ?? '—'}</td>
                      <td className="py-3 pr-4">
                        <Badge variant="info">{formatCategory(e.category)}</Badge>
                      </td>
                      <td className="py-3 pr-4 text-right tabular-nums font-semibold text-slate-900 dark:text-slate-100">
                        {formatCurrency(e.amount, e.currency)}
                      </td>
                      <td className="py-2.5 text-right">
                        <div className="inline-flex gap-1">
                          <Button variant="ghost" size="sm" onClick={() => startEdit(e)} aria-label={`Edit ${e.merchant ?? 'expense'}`}>
                            <Pencil className="h-3.5 w-3.5" />
                          </Button>
                          <Button
                            variant="ghost"
                            size="sm"
                            className="text-rose-600 hover:bg-rose-50 hover:text-rose-700 dark:text-rose-400 dark:hover:bg-rose-500/15 dark:hover:text-rose-300"
                            onClick={() => void handleRequestDelete(e.id)}
                            aria-label={`Delete ${e.merchant ?? 'expense'}`}
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </Button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>

      {challenge && (
        <ConfirmDeleteModal
          challenge={challenge}
          submitting={confirmBusy}
          error={confirmError}
          onConfirm={() => void handleConfirmDelete()}
          onCancel={() => void handleCancelDelete()}
        />
      )}
    </div>
  );
}
