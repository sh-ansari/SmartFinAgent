import { useCallback, useEffect, useState } from 'react';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { Card, CardContent, CardHeader, CardTitle } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { EmptyState, ErrorBanner, LoadingState } from '../components/ui/StateNotice';
import { useTheme } from '../hooks/useTheme';
import { analyticsService } from '../services/analyticsService';
import { extractApiErrorMessage } from '../services/api';
import type { MonthlySummaryResponse } from '../types/api';
import { currentIstYearMonth, formatCategory, formatCurrency, formatYearMonthLabel } from '../utils/format';

export function Analytics() {
  const { isDark } = useTheme();
  const initial = currentIstYearMonth();
  const [monthValue, setMonthValue] = useState(`${initial.year}-${String(initial.month).padStart(2, '0')}`);
  const [summary, setSummary] = useState<MonthlySummaryResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadAnalytics = useCallback(async () => {
    const [y, m] = monthValue.split('-').map(Number);
    if (!y || !m) return;
    setLoading(true);
    setError(null);
    try {
      const data = await analyticsService.getMonthlySummary(y, m);
      setSummary(data);
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Unable to load monthly analytics.'));
    } finally {
      setLoading(false);
    }
  }, [monthValue]);

  useEffect(() => {
    void loadAnalytics();
  }, [loadAnalytics]);

  const chartData =
    summary?.categoryTotals.map((c) => ({
      name: formatCategory(c.category),
      total: Number(c.totalAmount),
      percentage: Number(c.percentage),
      count: c.transactionCount,
    })) ?? [];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Analytics</h1>
          <p className="text-sm text-slate-500 dark:text-slate-400">All totals, averages, and percentages are calculated by the Java backend.</p>
        </div>
        <Input
          type="month"
          className="w-44"
          value={monthValue}
          onChange={(e) => setMonthValue(e.target.value)}
          aria-label="Select month"
        />
      </div>

      {loading ? (
        <LoadingState message="Calculating monthly analytics..." />
      ) : error ? (
        <ErrorBanner message={error} onRetry={loadAnalytics} />
      ) : summary ? (
        <>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <MetricCard label="Total Spent" value={formatCurrency(summary.totalSpent, summary.currency)} />
            <MetricCard label="Transactions" value={String(summary.transactionCount)} />
            <MetricCard label="Average Expense" value={formatCurrency(summary.averageExpense, summary.currency)} />
            <MetricCard label="Largest Expense" value={formatCurrency(summary.largestExpense, summary.currency)} />
          </div>

          {summary.excludedOtherCurrencyCount > 0 && (
            <p className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-2 text-xs text-amber-800 dark:border-amber-500/30 dark:bg-amber-500/10 dark:text-amber-200">
              {summary.excludedOtherCurrencyCount} transaction(s) in other currencies were excluded from the {summary.currency} total.
            </p>
          )}

          <Card>
            <CardHeader>
              <CardTitle>Category Spending — {formatYearMonthLabel(summary.year, summary.month)}</CardTitle>
            </CardHeader>
            <CardContent>
              {chartData.length > 0 ? (
                <div className="h-72">
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={chartData} margin={{ top: 8, right: 16, left: 16, bottom: 24 }}>
                      <CartesianGrid strokeDasharray="3 3" stroke={isDark ? '#334155' : '#e2e8f0'} />
                      <XAxis dataKey="name" tick={{ fontSize: 12, fill: isDark ? '#94a3b8' : '#475569' }} />
                      <YAxis tick={{ fontSize: 12, fill: isDark ? '#94a3b8' : '#475569' }} />
                      <Tooltip
                        formatter={(value) => formatCurrency(Number(value), summary.currency)}
                        contentStyle={{
                          borderRadius: '12px',
                          border: isDark ? '1px solid #334155' : '1px solid #e2e8f0',
                          backgroundColor: isDark ? '#0f172a' : '#ffffff',
                          color: isDark ? '#f1f5f9' : '#0f172a',
                          fontSize: '12px',
                        }}
                        itemStyle={{ color: isDark ? '#e2e8f0' : '#0f172a' }}
                      />
                      <Bar dataKey="total" fill={isDark ? '#6366f1' : '#4f46e5'} radius={[6, 6, 0, 0]} />
                    </BarChart>
                  </ResponsiveContainer>
                </div>
              ) : (
                <EmptyState title="No data for this month" description="Add expenses in this period to view category charts." />
              )}
            </CardContent>
          </Card>
        </>
      ) : null}
    </div>
  );
}

function MetricCard({ label, value }: { label: string; value: string }) {
  return (
    <Card className="transition-transform duration-150 hover:-translate-y-0.5">
      <CardContent className="p-5">
        <p className="text-xs font-semibold text-slate-500 dark:text-slate-400">{label}</p>
        <p className="mt-2 tabular-nums text-2xl font-bold tracking-tight text-slate-900 dark:text-white">{value}</p>
      </CardContent>
    </Card>
  );
}
