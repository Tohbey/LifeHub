import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { params } from './http-params';
import { Page } from './models';
import { Frequency } from './planner.api';

export type EntryType = 'INCOME' | 'EXPENSE';
export interface Category { id: string; type: EntryType; name: string; }
export interface Split { userId: string; amount: number; }
export interface Transaction {
  id: string; type: EntryType; description: string; amount: number; currency: string; categoryId: string | null;
  payerUserId: string; occurredAt: string; createdByUserId: string; splits: Split[];
  /** The recurring rule that recorded it, or null for one entered by hand. */
  recurringTransactionId?: string | null;
}
export interface CreateTransaction {
  type: EntryType; description: string; amount: number; currency: string; categoryId?: string | null;
  payerUserId?: string | null; occurredAt: string; splits?: Split[];
}
export interface Budget {
  id: string; categoryId: string; monthlyLimit: number; currency: string; periodStart: string; periodEnd: string; spent: number;
}
export interface FinanceSummary {
  from: string; to: string;
  currencies: {
    currency: string; income: number; expense: number; net: number;
    expenseByCategory: { categoryId: string | null; name: string; amount: number }[];
  }[];
}

export interface SavingsGoal {
  id: string; name: string; targetAmount: number; savedAmount: number; remaining: number; currency: string;
  targetDate: string | null; percent: number; monthlyNeeded: number | null; reachedAt: string | null;
  createdByUserId: string; createdAt: string;
}
export interface SavingsContribution { id: string; userId: string; amount: number; note: string | null; createdAt: string; }

export interface RecurringTransaction {
  id: string; type: EntryType; description: string; amount: number; currency: string; categoryId: string | null;
  payerUserId: string; subscription: boolean; frequency: Frequency; interval: number; startsOn: string;
  until: string | null; nextRunOn: string | null; reminderDaysBefore: number | null; paused: boolean;
  monthlyCost: number; lastTransactionId: string | null; createdByUserId: string; createdAt: string;
}
export interface CreateRecurring {
  type: EntryType; description: string; amount: number; currency: string; categoryId?: string | null;
  payerUserId?: string | null; subscription?: boolean; frequency: Frequency; interval: number; startsOn: string;
  until?: string | null; reminderDaysBefore?: number | null;
}
export interface UpdateRecurring {
  description?: string; amount?: number; categoryId?: string; clearCategory?: boolean; payerUserId?: string;
  subscription?: boolean; until?: string; clearUntil?: boolean; reminderDaysBefore?: number; clearReminder?: boolean;
  paused?: boolean;
}
export interface SubscriptionSummary {
  totals: { currency: string; count: number; monthlyCost: number; yearlyCost: number }[];
  days: number;
  upcoming: { recurringTransactionId: string; description: string; amount: number; currency: string; renewsOn: string }[];
}

export interface MonthlyTrend {
  from: string; to: string;
  currencies: {
    currency: string; totalIncome: number; totalExpense: number; averageIncome: number; averageExpense: number;
    months: { month: string; income: number; expense: number; net: number }[];
  }[];
}
export interface CategoryReport {
  from: string; to: string; previousFrom: string; previousTo: string;
  currencies: {
    currency: string; total: number; previousTotal: number;
    categories: {
      categoryId: string | null; name: string; amount: number; previousAmount: number; change: number;
      changePercent: number | null; sharePercent: number;
    }[];
  }[];
}
export interface MemberReport {
  from: string; to: string;
  currencies: { currency: string; members: { userId: string; paid: number; share: number; balance: number; income: number }[] }[];
}

/** finance: transactions, categories, budgets and summaries of one workspace. */
@Injectable({ providedIn: 'root' })
export class FinanceApi {
  private readonly http = inject(HttpClient);

  /** GET /workspaces/{id}/transactions with optional filters. */
  transactions(ws: string, filter: { type?: EntryType | ''; categoryId?: string; page?: number }): Promise<Page<Transaction>> {
    return firstValueFrom(this.http.get<Page<Transaction>>(`/api/v1/workspaces/${ws}/transactions`,
      { params: params({ type: filter.type, categoryId: filter.categoryId, page: filter.page ?? 0, size: 20 }) }));
  }

  /** POST /workspaces/{id}/transactions. */
  createTransaction(ws: string, body: CreateTransaction): Promise<Transaction> {
    return firstValueFrom(this.http.post<Transaction>(`/api/v1/workspaces/${ws}/transactions`, body));
  }

  /** PATCH /workspaces/{id}/transactions/{transactionId}. */
  updateTransaction(ws: string, id: string, body: Partial<CreateTransaction> & { clearCategory?: boolean }): Promise<Transaction> {
    return firstValueFrom(this.http.patch<Transaction>(`/api/v1/workspaces/${ws}/transactions/${id}`, body));
  }

  /** DELETE /workspaces/{id}/transactions/{transactionId}. */
  deleteTransaction(ws: string, id: string): Promise<unknown> {
    return firstValueFrom(this.http.delete(`/api/v1/workspaces/${ws}/transactions/${id}`));
  }

  /** GET /workspaces/{id}/finance/categories. */
  categories(ws: string): Promise<Page<Category>> {
    return firstValueFrom(this.http.get<Page<Category>>(`/api/v1/workspaces/${ws}/finance/categories`, { params: params({ size: 100 }) }));
  }

  /** POST /workspaces/{id}/finance/categories. */
  createCategory(ws: string, body: { type: EntryType; name: string }): Promise<Category> {
    return firstValueFrom(this.http.post<Category>(`/api/v1/workspaces/${ws}/finance/categories`, body));
  }

  /** PATCH /workspaces/{id}/finance/categories/{categoryId}: renames a category. Owners and admins. */
  renameCategory(ws: string, id: string, name: string): Promise<Category> {
    return firstValueFrom(this.http.patch<Category>(`/api/v1/workspaces/${ws}/finance/categories/${id}`, { name }));
  }

  /** DELETE /workspaces/{id}/finance/categories/{categoryId}: deletes an unused category. Owners and admins. */
  deleteCategory(ws: string, id: string): Promise<unknown> {
    return firstValueFrom(this.http.delete(`/api/v1/workspaces/${ws}/finance/categories/${id}`));
  }

  /** PATCH /workspaces/{id}/budgets/{budgetId}: changes the monthly limit. Owners and admins. */
  updateBudget(ws: string, id: string, monthlyLimit: number): Promise<Budget> {
    return firstValueFrom(this.http.patch<Budget>(`/api/v1/workspaces/${ws}/budgets/${id}`, { monthlyLimit }));
  }

  /** DELETE /workspaces/{id}/budgets/{budgetId}. Owners and admins. */
  deleteBudget(ws: string, id: string): Promise<unknown> {
    return firstValueFrom(this.http.delete(`/api/v1/workspaces/${ws}/budgets/${id}`));
  }

  /** GET /workspaces/{id}/finance/export: the CSV file and its name. This month when no range is given. */
  async exportCsv(ws: string, from?: string, to?: string): Promise<{ fileName: string; blob: Blob }> {
    const response = await firstValueFrom(this.http.get(`/api/v1/workspaces/${ws}/finance/export`,
      { params: params({ from, to }), responseType: 'blob', observe: 'response' }));
    const disposition = response.headers.get('Content-Disposition') ?? '';
    const fileName = /filename="?([^";]+)"?/.exec(disposition)?.[1] ?? 'lifehub-transactions.csv';
    return { fileName, blob: response.body! };
  }

  /** GET /workspaces/{id}/budgets. */
  budgets(ws: string): Promise<Page<Budget>> {
    return firstValueFrom(this.http.get<Page<Budget>>(`/api/v1/workspaces/${ws}/budgets`, { params: params({ size: 100 }) }));
  }

  /** POST /workspaces/{id}/budgets: owners and admins. */
  createBudget(ws: string, body: { categoryId: string; monthlyLimit: number; currency: string }): Promise<Budget> {
    return firstValueFrom(this.http.post<Budget>(`/api/v1/workspaces/${ws}/budgets`, body));
  }

  /** GET /workspaces/{id}/finance/summary, this month when no range is given. */
  summary(ws: string, from?: string, to?: string): Promise<FinanceSummary> {
    return firstValueFrom(this.http.get<FinanceSummary>(`/api/v1/workspaces/${ws}/finance/summary`, { params: params({ from, to }) }));
  }

  /** GET /workspaces/{id}/savings-goals. */
  savingsGoals(ws: string): Promise<Page<SavingsGoal>> {
    return firstValueFrom(this.http.get<Page<SavingsGoal>>(`/api/v1/workspaces/${ws}/savings-goals`, { params: params({ size: 100 }) }));
  }

  /** POST /workspaces/{id}/savings-goals. */
  createSavingsGoal(ws: string, body: { name: string; targetAmount: number; currency: string; targetDate?: string | null }): Promise<SavingsGoal> {
    return firstValueFrom(this.http.post<SavingsGoal>(`/api/v1/workspaces/${ws}/savings-goals`, body));
  }

  /** PATCH /workspaces/{id}/savings-goals/{goalId}: the creator, an owner or an admin. */
  updateSavingsGoal(ws: string, id: string,
      body: { name?: string; targetAmount?: number; targetDate?: string; clearTargetDate?: boolean }): Promise<SavingsGoal> {
    return firstValueFrom(this.http.patch<SavingsGoal>(`/api/v1/workspaces/${ws}/savings-goals/${id}`, body));
  }

  /** DELETE /workspaces/{id}/savings-goals/{goalId}. */
  deleteSavingsGoal(ws: string, id: string): Promise<unknown> {
    return firstValueFrom(this.http.delete(`/api/v1/workspaces/${ws}/savings-goals/${id}`));
  }

  /** GET /workspaces/{id}/savings-goals/{goalId}/contributions, newest first. */
  contributions(ws: string, id: string): Promise<Page<SavingsContribution>> {
    return firstValueFrom(this.http.get<Page<SavingsContribution>>(`/api/v1/workspaces/${ws}/savings-goals/${id}/contributions`,
      { params: params({ size: 50 }) }));
  }

  /** POST /workspaces/{id}/savings-goals/{goalId}/contributions: a negative amount withdraws. Returns the goal. */
  contribute(ws: string, id: string, body: { amount: number; note?: string }): Promise<SavingsGoal> {
    return firstValueFrom(this.http.post<SavingsGoal>(`/api/v1/workspaces/${ws}/savings-goals/${id}/contributions`, body));
  }

  /** GET /workspaces/{id}/finance/recurring-transactions; subscription narrows to subscriptions (true) or the rest. */
  recurring(ws: string, subscription?: boolean): Promise<Page<RecurringTransaction>> {
    return firstValueFrom(this.http.get<Page<RecurringTransaction>>(`/api/v1/workspaces/${ws}/finance/recurring-transactions`,
      { params: params({ subscription, size: 100 }) }));
  }

  /** POST /workspaces/{id}/finance/recurring-transactions. */
  createRecurring(ws: string, body: CreateRecurring): Promise<RecurringTransaction> {
    return firstValueFrom(this.http.post<RecurringTransaction>(`/api/v1/workspaces/${ws}/finance/recurring-transactions`, body));
  }

  /** PATCH /workspaces/{id}/finance/recurring-transactions/{ruleId}. */
  updateRecurring(ws: string, id: string, body: UpdateRecurring): Promise<RecurringTransaction> {
    return firstValueFrom(this.http.patch<RecurringTransaction>(`/api/v1/workspaces/${ws}/finance/recurring-transactions/${id}`, body));
  }

  /** DELETE /workspaces/{id}/finance/recurring-transactions/{ruleId}; recorded transactions stay. */
  deleteRecurring(ws: string, id: string): Promise<unknown> {
    return firstValueFrom(this.http.delete(`/api/v1/workspaces/${ws}/finance/recurring-transactions/${id}`));
  }

  /** GET /workspaces/{id}/finance/subscriptions/summary. */
  subscriptionSummary(ws: string, days = 30): Promise<SubscriptionSummary> {
    return firstValueFrom(this.http.get<SubscriptionSummary>(`/api/v1/workspaces/${ws}/finance/subscriptions/summary`,
      { params: params({ days }) }));
  }

  /** GET /workspaces/{id}/finance/reports/monthly; months are YYYY-MM, the last twelve when empty. */
  monthlyReport(ws: string, from?: string, to?: string): Promise<MonthlyTrend> {
    return firstValueFrom(this.http.get<MonthlyTrend>(`/api/v1/workspaces/${ws}/finance/reports/monthly`,
      { params: params({ from: from || undefined, to: to || undefined }) }));
  }

  /** GET /workspaces/{id}/finance/reports/categories; this month when empty. */
  categoryReport(ws: string, from?: string, to?: string): Promise<CategoryReport> {
    return firstValueFrom(this.http.get<CategoryReport>(`/api/v1/workspaces/${ws}/finance/reports/categories`,
      { params: params({ from: from || undefined, to: to || undefined }) }));
  }

  /** GET /workspaces/{id}/finance/reports/members; this month when empty. */
  memberReport(ws: string, from?: string, to?: string): Promise<MemberReport> {
    return firstValueFrom(this.http.get<MemberReport>(`/api/v1/workspaces/${ws}/finance/reports/members`,
      { params: params({ from: from || undefined, to: to || undefined }) }));
  }
}
