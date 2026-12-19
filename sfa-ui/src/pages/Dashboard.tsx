import { AlertTriangle, ArrowRight, IndianRupee, PiggyBank, Receipt, Wallet } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from 'recharts';
import { Badge } from '../components/ui/Badge';
import { Card, CardContent, CardHeader, CardTitle } from '../components/ui/Card';
import { EmptyState, ErrorBanner, LoadingState } from '../components/ui/StateNotice';
import { useTheme } from '../hooks/useTheme';
import { analyticsService } from '../services/analyticsService';
import { extractApiErrorMessage } from '../services/api';
import { budgetService } from '../services/budgetService';
import { expenseService } from '../services/expenseService';
import type {
  BudgetAlertsCheckResponse,
  BudgetUtilizationResponse,
  ExpenseResponse,
  MonthlySummaryResponse,
} from '../types/api';
import { currentIstYearMonth, formatCategory, formatCurrency, formatYearMonthLabel } from '../utils/format';

const CHART_COLORS = ['#4f46e5', '#06b6d4', '#10b981', '#f59e0b', '#ec4899', '#8b5cf6', '#64748b'];

export function Dashboard() {
  const { isDark } = useTheme();
  const { year, month } = currentIstYearMonth();
  const [summary, setSummary] = useState<MonthlySummaryResponse | null>(null);
  const [utilization, setUtilization] = useState<BudgetUtilizationResponse[]>([]);
  const [alerts, setAlerts] = useState<BudgetAlertsCheckResponse | null>(null);
  const [recentExpenses, setRecentExpenses] = useState<ExpenseResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [summaryData, utilizationData, alertsData, expensesData] = await Promise.all([
        analyticsService.getMonthlySummary(year, month),
        budgetService.getUtilization(year, month),
        budgetService.checkAlerts(year, month),
        expenseService.list(),
      ]);
      setSummary(summaryData);
      setUtilization(utilizationData);
      setAlerts(alertsData);
      setRecentExpenses(expensesData.slice(0, 6));
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Unable to load dashboard data.'));
    } finally {
      setLoading(false);
    }
  }, [year, month]);

  useEffect(() => {
    void loadDashboard();
  }, [loadDashboard]);

  if (loading) return <LoadingState message="Loading dashboard..." />;
  if (error) return <ErrorBanner message={error} onRetry={loadDashboard} />;

  const overallBudget = utilization.find((b) => b.scope === 'OVERALL') ?? null;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Dashboard</h1>
          <p className="mt-0.5 text-sm text-slate-500 dark:text-slate-400">Overview for {formatYearMonthLabel(year, month)}</p>
        </div>
        <Link
          to="/chat"
          className="inline-flex items-center gap-2 rounded-xl bg-gradient-to-b from-indigo-500 to-indigo-600 px-4 py-2.5 text-sm font-medium text-white shadow-sm shadow-indigo-600/25 transition-all hover:from-indigo-600 hover:to-indigo-700 hover:shadow-md"
        >
          Ask AI Assistant
          <ArrowRight className="h-4 w-4" />
        </Link>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard
          label="Monthly Spending"
          value={formatCurrency(summary?.totalSpent, summary?.currency)}
          icon={IndianRupee}
          accent="indigo"
          sub={`${summary?.transactionCount ?? 0} transactions`}
        />
        <StatCard
          label="Overall Budget"
          value={overallBudget ? formatCurrency(overallBudget.monthlyLimit, overallBudget.currency) : 'Not set'}
          icon={PiggyBank}
          accent="violet"
          sub={overallBudget ? `${overallBudget.utilizationPercent}% used` : 'Configure in Budgets'}
        />
        <StatCard
          label="Remaining Budget"
          value={overallBudget ? formatCurrency(overallBudget.remainingAmount, overallBudget.currency) : '—'}
          icon={Wallet}
          accent={overallBudget?.overBudget ? 'rose' : 'emerald'}
          sub={
            overallBudget?.overBudget
              ? `Overrun: ${formatCurrency(overallBudget.overrunAmount)}`
              : 'Backend calculated'
          }
          highlightDanger={overallBudget?.overBudget}
        />
        <StatCard
          label="Active Alerts"
          value={String(alerts?.activeAlerts.length ?? 0)}
          icon={AlertTriangle}
          accent={(alerts?.activeAlerts.length ?? 0) > 0 ? 'amber' : 'slate'}
          sub="50 / 75 / 90 / 100% thresholds"
          highlightDanger={(alerts?.activeAlerts.length ?? 0) > 0}
        />
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>Spending by Category</CardTitle>
            <Link to="/analytics" className="text-xs font-semibold text-indigo-600 hover:text-indigo-700 dark:text-indigo-400 dark:hover:text-indigo-300">
              Full analytics →
            </Link>
          </CardHeader>
          <CardContent>
            {summary && summary.categoryTotals.length > 0 ? (
              <div className="grid items-center gap-6 sm:grid-cols-2">
                <div className="h-56">
                  <ResponsiveContainer width="100%" height="100%">
                    <PieChart>
                      <Pie
                        data={summary.categoryTotals}
                        dataKey="totalAmount"
                        nameKey="category"
                        cx="50%"
                        cy="50%"
                        innerRadius={54}
                        outerRadius={84}
                        paddingAngle={2}
                      >
                        {summary.categoryTotals.map((entry, idx) => (
                          <Cell key={entry.category} fill={CHART_COLORS[idx % CHART_COLORS.length]} stroke="none" />
                        ))}
                      </Pie>
                      <Tooltip
                        formatter={(value) => formatCurrency(Number(value), summary.currency)}
                        contentStyle={{
                          borderRadius: '12px',
                          border: isDark ? '1px solid #334155' : '1px solid #e2e8f0',
                          backgroundColor: isDark ? '#0f172a' : '#ffffff',
                          color: isDark ? '#f1f5f9' : '#0f172a',
                          boxShadow: '0 8px 24px -12px rgba(15,23,42,0.35)',
                          fontSize: '12px',
                        }}
                        itemStyle={{ color: isDark ? '#e2e8f0' : '#0f172a' }}
                      />
                    </PieChart>
                  </ResponsiveContainer>
                </div>
                <ul className="space-y-2.5 text-sm">
                  {summary.categoryTotals.map((item, idx) => (
                    <li
                      key={item.category}
                      className="flex items-center justify-between gap-2 rounded-lg px-2 py-1 transition-colors hover:bg-slate-50 dark:hover:bg-slate-800/60"
                    >
                      <span className="flex items-center gap-2.5 text-slate-700 dark:text-slate-300">
                        <span
                          className="h-2.5 w-2.5 shrink-0 rounded-full"
                          style={{ backgroundColor: CHART_COLORS[idx % CHART_COLORS.length] }}
                        />
                        <span className="font-medium">{formatCategory(item.category)}</span>
                      </span>
                      <span className="tabular-nums font-semibold text-slate-900 dark:text-slate-100">
                        {formatCurrency(item.totalAmount, summary.currency)}
                      </span>
                    </li>
                  ))}
                </ul>
              </div>
            ) : (
              <EmptyState title="No spending yet" description="Add an expense to see your category breakdown." />
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Budget Utilization</CardTitle>
            <Link to="/budgets" className="text-xs font-semibold text-indigo-600 hover:text-indigo-700 dark:text-indigo-400 dark:hover:text-indigo-300">
              Manage budgets →
            </Link>
          </CardHeader>
          <CardContent>
            {utilization.length > 0 ? (
              <div className="space-y-5">
                {utilization.map((b) => {
                  const barWidth = Math.min(100, Math.max(0, Number(b.utilizationPercent)));
                  return (
                    <div key={b.budgetId} className="space-y-2">
                      <div className="flex items-center justify-between gap-2 text-sm">
                        <span className="font-semibold text-slate-800 dark:text-slate-200">{formatCategory(b.category)}</span>
                        <div className="flex items-center gap-2">
                          <span className="tabular-nums text-xs text-slate-500 dark:text-slate-400">
                            {formatCurrency(b.spentAmount, b.currency)} / {formatCurrency(b.monthlyLimit, b.currency)}
                          </span>
                          <Badge variant={b.overBudget ? 'danger' : b.utilizationPercent >= 75 ? 'warning' : 'success'}>
                            {b.utilizationPercent}%
                          </Badge>
                        </div>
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
                    </div>
                  );
                })}
              </div>
            ) : (
              <EmptyState
                title="No budgets for this month"
                description="Set an overall or category budget to track utilization."
              />
            )}
          </CardContent>
        </Card>
      </div>

      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2">
            <Receipt className="h-4 w-4 text-slate-400" />
            Recent Transactions
          </CardTitle>
          <Link to="/expenses" className="text-xs font-semibold text-indigo-600 hover:text-indigo-700 dark:text-indigo-400 dark:hover:text-indigo-300">
            View all →
          </Link>
        </CardHeader>
        <CardContent className="pt-2">
          {recentExpenses.length > 0 ? (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-100 text-[11px] font-semibold uppercase tracking-wider text-slate-400 dark:border-slate-800 dark:text-slate-500">
                  <tr>
                    <th className="py-3 pr-4">Date</th>
                    <th className="py-3 pr-4">Merchant</th>
                    <th className="py-3 pr-4">Category</th>
                    <th className="py-3 text-right">Amount</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                  {recentExpenses.map((e) => (
                    <tr key={e.id} className="transition-colors hover:bg-slate-50/80 dark:hover:bg-slate-800/50">
                      <td className="py-3 pr-4 tabular-nums text-slate-500 dark:text-slate-400">{e.expenseDate}</td>
                      <td className="py-3 pr-4 font-semibold text-slate-900 dark:text-slate-100">{e.merchant ?? '—'}</td>
                      <td className="py-3 pr-4">
                        <Badge variant="info">{formatCategory(e.category)}</Badge>
                      </td>
                      <td className="py-3 text-right tabular-nums font-semibold text-slate-900 dark:text-slate-100">
                        {formatCurrency(e.amount, e.currency)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : (
            <EmptyState
              title="No transactions yet"
              description="Record your first expense in Expenses or via AI Chat."
            />
          )}
        </CardContent>
      </Card>
    </div>
  );
}

const ACCENT_STYLES = {
  indigo: 'bg-indigo-50 text-indigo-600 ring-indigo-100 dark:bg-indigo-500/15 dark:text-indigo-300 dark:ring-indigo-400/20',
  violet: 'bg-violet-50 text-violet-600 ring-violet-100 dark:bg-violet-500/15 dark:text-violet-300 dark:ring-violet-400/20',
  emerald: 'bg-emerald-50 text-emerald-600 ring-emerald-100 dark:bg-emerald-500/15 dark:text-emerald-300 dark:ring-emerald-400/20',
  amber: 'bg-amber-50 text-amber-600 ring-amber-100 dark:bg-amber-500/15 dark:text-amber-300 dark:ring-amber-400/20',
  rose: 'bg-rose-50 text-rose-600 ring-rose-100 dark:bg-rose-500/15 dark:text-rose-300 dark:ring-rose-400/20',
  slate: 'bg-slate-100 text-slate-600 ring-slate-200 dark:bg-slate-800 dark:text-slate-400 dark:ring-slate-700',
};

function StatCard({
  label,
  value,
  sub,
  icon: Icon,
  accent,
  highlightDanger = false,
}: {
  label: string;
  value: string;
  sub: string;
  icon: typeof IndianRupee;
  accent: keyof typeof ACCENT_STYLES;
  highlightDanger?: boolean;
}) {
  return (
    <Card className="transition-transform duration-150 hover:-translate-y-0.5">
      <CardContent className="p-5">
        <div className="flex items-center justify-between gap-2">
          <span className="text-xs font-semibold text-slate-500 dark:text-slate-400">{label}</span>
          <div className={`rounded-xl p-2 ring-1 ring-inset ${ACCENT_STYLES[accent]}`}>
            <Icon className="h-4 w-4" />
          </div>
        </div>
        <p
          className={`mt-3 tabular-nums text-2xl font-bold tracking-tight ${
            highlightDanger ? 'text-rose-600 dark:text-rose-400' : 'text-slate-900 dark:text-white'
          }`}
        >
          {value}
        </p>
        <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">{sub}</p>
      </CardContent>
    </Card>
  );
}
