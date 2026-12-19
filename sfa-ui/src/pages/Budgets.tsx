import { Bell, Plus } from 'lucide-react';
import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardContent, CardHeader, CardTitle } from '../components/ui/Card';
import { Input, Select } from '../components/ui/Input';
import { EmptyState, ErrorBanner, LoadingState } from '../components/ui/StateNotice';
import { extractApiErrorMessage } from '../services/api';
import { budgetService } from '../services/budgetService';
import {
  EXPENSE_CATEGORIES,
  type BudgetAlertsCheckResponse,
  type BudgetUtilizationResponse,
  type ExpenseCategory,
} from '../types/api';
import { currentIstYearMonth, formatCategory, formatCurrency, formatDateTime, formatYearMonthLabel } from '../utils/format';

export function Budgets() {
  const initial = currentIstYearMonth();
  const [monthValue, setMonthValue] = useState(`${initial.year}-${String(initial.month).padStart(2, '0')}`);
  const [utilization, setUtilization] = useState<BudgetUtilizationResponse[]>([]);
  const [alerts, setAlerts] = useState<BudgetAlertsCheckResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  const [scope, setScope] = useState<ExpenseCategory | ''>('');
  const [limit, setLimit] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const loadBudgets = useCallback(async () => {
    const [y, m] = monthValue.split('-').map(Number);
    if (!y || !m) return;
    setLoading(true);
    setError(null);
    try {
      const [utilData, alertData] = await Promise.all([
        budgetService.getUtilization(y, m),
        budgetService.checkAlerts(y, m),
      ]);
      setUtilization(utilData);
      setAlerts(alertData);
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Unable to load budgets.'));
    } finally {
      setLoading(false);
    }
  }, [monthValue]);

  useEffect(() => {
    void loadBudgets();
  }, [loadBudgets]);

  async function handleCreate(event: FormEvent) {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    setFeedback(null);
    try {
      await budgetService.create({
        category: scope || null,
        monthlyLimit: Number(limit),
        budgetMonth: monthValue,
      });
      setLimit('');
      setFeedback('Budget created successfully.');
      await loadBudgets();
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Unable to create budget.'));
    } finally {
      setSubmitting(false);
    }
  }

  const [year, month] = monthValue.split('-').map(Number);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Budgets</h1>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            Track monthly limits and backend-evaluated threshold alerts for {formatYearMonthLabel(year, month)}.
          </p>
        </div>
        <Input
          type="month"
          className="w-44"
          value={monthValue}
          onChange={(e) => setMonthValue(e.target.value)}
          aria-label="Select budget month"
        />
      </div>

      {error && <ErrorBanner message={error} onRetry={loadBudgets} />}
      {feedback && (
        <div className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-2.5 text-sm text-emerald-800 dark:border-emerald-500/30 dark:bg-emerald-500/10 dark:text-emerald-200">
          {feedback}
        </div>
      )}

      <Card>
        <CardHeader>
          <CardTitle>Create Monthly Budget</CardTitle>
        </CardHeader>
        <CardContent>
          <form onSubmit={handleCreate} className="grid gap-3 sm:grid-cols-3">
            <Select value={scope} onChange={(e) => setScope(e.target.value as ExpenseCategory | '')}>
              <option value="">Overall monthly budget</option>
              {EXPENSE_CATEGORIES.map((c) => (
                <option key={c} value={c}>
                  {formatCategory(c)}
                </option>
              ))}
            </Select>
            <Input
              type="number"
              step="0.01"
              min="0.01"
              required
              placeholder="Monthly limit (INR)"
              value={limit}
              onChange={(e) => setLimit(e.target.value)}
            />
            <Button type="submit" disabled={submitting}>
              <Plus className="h-4 w-4" />
              {submitting ? 'Creating...' : 'Create Budget'}
            </Button>
          </form>
        </CardContent>
      </Card>

      {loading ? (
        <LoadingState message="Evaluating budgets..." />
      ) : utilization.length === 0 ? (
        <EmptyState title="No budgets configured" description="Create an overall or category budget above to start tracking utilization." />
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {utilization.map((b) => {
            const barWidth = Math.min(100, Math.max(0, Number(b.utilizationPercent)));
            return (
              <Card key={b.budgetId}>
                <CardContent className="space-y-3 p-5">
                  <div className="flex items-center justify-between">
                    <h3 className="text-base font-semibold text-slate-900 dark:text-white">{formatCategory(b.category)}</h3>
                    <Badge variant={b.overBudget ? 'danger' : b.utilizationPercent >= 75 ? 'warning' : 'success'}>
                      {b.overBudget ? `Overrun (${b.utilizationPercent}%)` : `${b.utilizationPercent}%`}
                    </Badge>
                  </div>
                  <div className="h-2.5 w-full overflow-hidden rounded-full bg-slate-100 dark:bg-slate-800">
                    <div
                      className={`h-full rounded-full transition-all duration-500 ${
                        b.overBudget
                          ? 'bg-gradient-to-r from-rose-500 to-rose-600'
                          : b.utilizationPercent >= 75
                            ? 'bg-gradient-to-r from-amber-400 to-amber-500'
                            : 'bg-gradient-to-r from-emerald-400 to-emerald-500'
                      }`}
                      style={{ width: `${barWidth}%` }}
                    />
                  </div>
                  <div className="grid grid-cols-3 gap-2 text-xs">
                    <div>
                      <p className="text-slate-500 dark:text-slate-400">Spent</p>
                      <p className="tabular-nums font-semibold text-slate-900 dark:text-slate-100">{formatCurrency(b.spentAmount, b.currency)}</p>
                    </div>
                    <div>
                      <p className="text-slate-500 dark:text-slate-400">Limit</p>
                      <p className="tabular-nums font-semibold text-slate-900 dark:text-slate-100">{formatCurrency(b.monthlyLimit, b.currency)}</p>
                    </div>
                    <div>
                      <p className="text-slate-500 dark:text-slate-400">{b.overBudget ? 'Overrun' : 'Remaining'}</p>
                      <p className={`tabular-nums font-semibold ${b.overBudget ? 'text-rose-600 dark:text-rose-400' : 'text-emerald-700 dark:text-emerald-400'}`}>
                        {formatCurrency(b.overBudget ? b.overrunAmount : b.remainingAmount, b.currency)}
                      </p>
                    </div>
                  </div>
                </CardContent>
              </Card>
            );
          })}
        </div>
      )}

      {alerts && alerts.activeAlerts.length > 0 && (
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Bell className="h-4 w-4 text-amber-600" />
              Active Threshold Alerts ({alerts.activeAlerts.length})
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-2">
            {alerts.activeAlerts.map((alert) => (
              <div
                key={alert.alertId}
                className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-200 bg-amber-50 px-4 py-2.5 text-sm text-amber-900 dark:border-amber-500/30 dark:bg-amber-500/10 dark:text-amber-200"
              >
                <span>
                  <strong>{formatCategory(alert.category)}</strong> reached{' '}
                  <strong>{alert.thresholdPercent}%</strong> ({alert.utilizationPercent}% used —{' '}
                  {formatCurrency(alert.spentAmount, alert.currency)} of {formatCurrency(alert.limitAmount, alert.currency)})
                </span>
                <span className="text-xs text-amber-700 dark:text-amber-300/80">{formatDateTime(alert.triggeredAt)}</span>
              </div>
            ))}
          </CardContent>
        </Card>
      )}
    </div>
  );
}
