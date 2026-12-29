import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { CategoryReport, FinanceApi, MemberReport, MonthlyTrend } from '../../core/api/finance.api';
import { WorkspaceService } from '../../core/workspace/workspace.service';
import { localMonth, monthLabel, money } from '../../shared/format';
import { runWithToast } from '../../shared/run';
import { ToastService } from '../../shared/toast.service';
import { FinanceNav } from './finance-nav';
import { TrendChart } from './trend-chart';

/** finance reports: the monthly trend, spending by category against the period before, and who paid what. */
@Component({
  selector: 'lh-reports',
  imports: [FormsModule, FinanceNav, TrendChart],
  template: `
    <header class="page-head"><div class="grow"><h1>Reports</h1><p class="subtitle">Where the money goes, month by month.</p></div></header>
    <lh-finance-nav />

    <section class="card">
      <div class="row">
        <h2 class="grow">Income and spending</h2>
        <label>Period
          <select name="months" [(ngModel)]="months" (ngModelChange)="loadTrend()">
            <option [ngValue]="6">Last 6 months</option><option [ngValue]="12">Last 12 months</option>
            <option [ngValue]="24">Last 24 months</option>
          </select>
        </label>
        @if ((trend()?.currencies?.length ?? 0) > 1) {
          <label>Currency
            <select name="trendCurrency" [ngModel]="trendRow().currency" (ngModelChange)="trendCurrencySignal.set($event)">
              @for (c of trend()!.currencies; track c.currency) { <option [value]="c.currency">{{ c.currency }}</option> }
            </select>
          </label>
        }
      </div>
      @if (trendRow(); as t) {
        <dl class="stats">
          <div><dt>Income</dt><dd>{{ money(t.totalIncome, t.currency) }}</dd></div>
          <div><dt>Spent</dt><dd>{{ money(t.totalExpense, t.currency) }}</dd></div>
          <div><dt>Average spent a month</dt><dd>{{ money(t.averageExpense, t.currency) }}</dd></div>
          <div><dt>Net</dt><dd [class.negative]="t.totalIncome < t.totalExpense">{{ money(t.totalIncome - t.totalExpense, t.currency) }}</dd></div>
        </dl>
        <lh-trend-chart [months]="t.months" [currency]="t.currency" />
        <details>
          <summary>Table view</summary>
          <table class="table">
            <thead><tr><th>Month</th><th class="num">Income</th><th class="num">Expense</th><th class="num">Net</th></tr></thead>
            <tbody>
              @for (m of t.months; track m.month) {
                <tr><td>{{ monthLabel(m.month) }}</td><td class="num">{{ money(m.income, t.currency) }}</td>
                  <td class="num">{{ money(m.expense, t.currency) }}</td>
                  <td class="num" [class.negative]="m.net < 0">{{ money(m.net, t.currency) }}</td></tr>
              }
            </tbody>
          </table>
        </details>
      } @else if (trend()) { <p class="muted">No transactions in this period.</p> }
    </section>

    <section class="card">
      <div class="row">
        <h2 class="grow">Breakdown</h2>
        <label>From <input name="from" type="month" [max]="to" [(ngModel)]="from" /></label>
        <label>To <input name="to" type="month" [min]="from" [(ngModel)]="to" /></label>
        <button class="button" (click)="loadBreakdown()" [disabled]="busy()">Show</button>
      </div>

      @if (categories(); as r) {
        <h3 class="subsection">Spending by category</h3>
        @if (r.currencies.length) {
          <p class="muted small">{{ period(r) }}</p>
        }
        @for (c of r.currencies; track c.currency) {
          <table class="table">
            <thead><tr><th>Category</th><th>Share</th><th class="num">Spent</th><th class="num">Before</th><th class="num">Change</th></tr></thead>
            <tbody>
              @for (row of c.categories; track row.categoryId ?? row.name) {
                <tr>
                  <td>{{ row.name }}</td>
                  <td><div class="share"><div class="bar"><span [style.width.%]="row.sharePercent"></span></div><span class="small">{{ row.sharePercent }}%</span></div></td>
                  <td class="num">{{ money(row.amount, c.currency) }}</td>
                  <td class="num muted">{{ money(row.previousAmount, c.currency) }}</td>
                  <td class="num">{{ change(row.changePercent, row.change, c.currency) }}</td>
                </tr>
              }
            </tbody>
            <tfoot><tr><th>Total</th><th></th><th class="num">{{ money(c.total, c.currency) }}</th>
              <th class="num muted">{{ money(c.previousTotal, c.currency) }}</th><th></th></tr></tfoot>
          </table>
        } @empty { <p class="muted">No spending in this period.</p> }
      }

      @if (members(); as r) {
        <h3 class="subsection">Who paid what</h3>
        @for (c of r.currencies; track c.currency) {
          <table class="table">
            <thead><tr><th>Member</th><th class="num">Paid</th><th class="num">Their share</th><th>Balance</th><th class="num">Income</th></tr></thead>
            <tbody>
              @for (m of c.members; track m.userId) {
                <tr>
                  <td>{{ ws.name(m.userId) }}</td>
                  <td class="num">{{ money(m.paid, c.currency) }}</td>
                  <td class="num">{{ money(m.share, c.currency) }}</td>
                  <td>{{ balance(m.balance, c.currency) }}</td>
                  <td class="num">{{ money(m.income, c.currency) }}</td>
                </tr>
              }
            </tbody>
          </table>
        } @empty { <p class="muted">No transactions in this period.</p> }
        <p class="hint">A member's share is their part of shared expenses plus what they paid that was not split.</p>
      }
    </section>
  `,
})
export class Reports implements OnInit {
  protected readonly ws = inject(WorkspaceService);
  private readonly api = inject(FinanceApi);
  private readonly toasts = inject(ToastService);

  protected readonly trend = signal<MonthlyTrend | null>(null);
  protected readonly categories = signal<CategoryReport | null>(null);
  protected readonly members = signal<MemberReport | null>(null);
  protected readonly busy = signal(false);
  protected readonly money = money;
  protected readonly monthLabel = monthLabel;

  protected months = 12;
  protected from = localMonth();
  protected to = localMonth();

  /** The trend of the chosen currency: the workspace's default when it has transactions, otherwise the first. */
  protected readonly trendRow = computed(() => {
    const rows = this.trend()?.currencies ?? [];
    return rows.find((r) => r.currency === this.trendCurrencySignal()) ?? rows.find((r) => r.currency === this.ws.defaultCurrency()) ?? rows[0];
  });
  protected readonly trendCurrencySignal = signal('');

  async ngOnInit(): Promise<void> {
    await Promise.all([this.loadTrend(), this.loadBreakdown()]);
  }

  /** GET /reports/monthly for the last N months, this one included. */
  protected async loadTrend(): Promise<void> {
    await runWithToast(this.busy, this.toasts, async () =>
      this.trend.set(await this.api.monthlyReport(this.id, localMonth(1 - this.months), localMonth())));
  }

  /** GET the category and member reports for the chosen months. */
  protected async loadBreakdown(): Promise<void> {
    await runWithToast(this.busy, this.toasts, async () => {
      const [categories, members] = await Promise.all([
        this.api.categoryReport(this.id, this.from, this.to), this.api.memberReport(this.id, this.from, this.to)]);
      this.categories.set(categories);
      this.members.set(members);
    });
  }

  /** "Nov 2026" or "Sep 2026 – Nov 2026". */
  protected range(from: string, to: string): string {
    return from === to ? monthLabel(from) : `${monthLabel(from)} – ${monthLabel(to)}`;
  }

  /** "Nov 2026, compared with Oct 2026."; just the period when there is nothing earlier to compare with. */
  protected period(r: CategoryReport): string {
    const shown = this.range(r.from, r.to);
    return r.previousFrom === r.from ? `${shown}.` : `${shown}, compared with ${this.range(r.previousFrom, r.previousTo)}.`;
  }

  /** "+50% (+£50.00)", "−20% (−£10.00)", "New" when there was nothing before, or "No change". */
  protected change(percent: number | null, change: number, currency: string): string {
    if (percent === null) {
      return change > 0 ? 'New' : '–';
    }
    if (change === 0) {
      return 'No change';
    }
    const sign = change > 0 ? '+' : '−';
    return `${sign}${Math.abs(percent)}% (${sign}${money(Math.abs(change), currency)})`;
  }

  /** "Is owed £20.00", "Owes £20.00" or "Even". */
  protected balance(value: number, currency: string): string {
    if (Math.abs(value) < 0.005) {
      return 'Even';
    }
    return value > 0 ? `Is owed ${money(value, currency)}` : `Owes ${money(-value, currency)}`;
  }

  private get id(): string {
    return this.ws.current()!.id;
  }
}
