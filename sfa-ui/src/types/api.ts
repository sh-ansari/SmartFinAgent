export type ExpenseCategory =
  | 'FOOD'
  | 'GROCERIES'
  | 'TRANSPORT'
  | 'UTILITIES'
  | 'RENT'
  | 'HEALTHCARE'
  | 'ENTERTAINMENT'
  | 'SHOPPING'
  | 'EDUCATION'
  | 'TRAVEL'
  | 'SUBSCRIPTIONS'
  | 'PERSONAL_CARE'
  | 'INVESTMENTS'
  | 'OTHER';

export const EXPENSE_CATEGORIES: ExpenseCategory[] = [
  'FOOD',
  'GROCERIES',
  'TRANSPORT',
  'UTILITIES',
  'RENT',
  'HEALTHCARE',
  'ENTERTAINMENT',
  'SHOPPING',
  'EDUCATION',
  'TRAVEL',
  'SUBSCRIPTIONS',
  'PERSONAL_CARE',
  'INVESTMENTS',
  'OTHER',
];

export interface ErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
  fieldErrors: Record<string, string>;
}

export interface UserProfile {
  id: string;
  email: string;
  displayName: string;
  role: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  accessTokenExpiresAt: string;
  user: UserProfile;
}

export interface RegisterRequest {
  email: string;
  password: string;
  displayName: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface ExpenseResponse {
  id: string;
  amount: number;
  currency: string;
  merchant: string | null;
  description: string | null;
  category: ExpenseCategory;
  expenseDate: string;
  createdAt: string;
  updatedAt: string;
}

export interface CreateExpenseRequest {
  amount: number;
  currency?: string;
  merchant?: string;
  description?: string;
  category: ExpenseCategory;
  expenseDate?: string;
}

export interface UpdateExpenseRequest {
  amount: number;
  currency?: string;
  merchant?: string;
  description?: string;
  category: ExpenseCategory;
  expenseDate: string;
}

export interface CategoryTotalResponse {
  category: ExpenseCategory;
  totalAmount: number;
  transactionCount: number;
  percentage: number;
}

export interface MonthlySummaryResponse {
  year: number;
  month: number;
  startDate: string;
  endDate: string;
  currency: string;
  totalSpent: number;
  transactionCount: number;
  averageExpense: number;
  largestExpense: number | null;
  categoryTotals: CategoryTotalResponse[];
  excludedOtherCurrencyCount: number;
}

export interface TopCategoriesResponse {
  year: number;
  month: number;
  currency: string;
  totalSpent: number;
  limit: number;
  categories: CategoryTotalResponse[];
  excludedOtherCurrencyCount: number;
}

export interface BudgetResponse {
  id: string;
  category: ExpenseCategory | null;
  scope: string;
  monthlyLimit: number;
  currency: string;
  year: number;
  month: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateBudgetRequest {
  category?: ExpenseCategory | null;
  monthlyLimit: number;
  currency?: string;
  budgetMonth?: string; // yyyy-MM
}

export interface UpdateBudgetRequest {
  monthlyLimit: number;
  currency?: string;
}

export interface BudgetUtilizationResponse {
  budgetId: string;
  category: ExpenseCategory | null;
  scope: string;
  year: number;
  month: number;
  currency: string;
  monthlyLimit: number;
  spentAmount: number;
  remainingAmount: number;
  overrunAmount: number;
  utilizationPercent: number;
  overBudget: boolean;
  highestReachedThreshold: number | null;
  reachedThresholds: number[];
  excludedOtherCurrencyCount: number;
}

export interface BudgetAlertResponse {
  alertId: string;
  budgetId: string;
  category: ExpenseCategory | null;
  scope: string;
  year: number;
  month: number;
  thresholdPercent: number;
  utilizationPercent: number;
  spentAmount: number;
  limitAmount: number;
  currency: string;
  triggeredAt: string;
}

export interface BudgetAlertsCheckResponse {
  year: number;
  month: number;
  newlyTriggeredAlerts: BudgetAlertResponse[];
  activeAlerts: BudgetAlertResponse[];
}

export type ConfirmationOperationType = 'DELETE_EXPENSE' | 'DELETE_BUDGET';
export type ConfirmationStatus = 'PENDING' | 'CONSUMED' | 'EXPIRED' | 'CANCELLED';

export interface ConfirmationChallengeResponse {
  confirmationId: string;
  confirmationToken: string;
  operationType: ConfirmationOperationType;
  transactionId: string;
  summary: string;
  status: ConfirmationStatus;
  expiresAt: string;
}

export interface ConfirmationSummaryResponse {
  confirmationId: string;
  operationType: ConfirmationOperationType;
  transactionId: string;
  summary: string;
  status: ConfirmationStatus;
  expiresAt: string;
}

export interface ConfirmationExecutionResponse {
  confirmationId: string;
  operationType: ConfirmationOperationType;
  transactionId: string;
  status: ConfirmationStatus;
  executedAt: string;
  message: string;
}

export interface ChatRequest {
  message: string;
  conversationId?: string;
}

export interface ChatResponse {
  conversationId: string;
  reply: string;
  model: string;
  timestamp: string;
}
