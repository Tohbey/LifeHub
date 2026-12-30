import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import {
  Category, CreateRecurring, EntryType, FinanceApi, RecurringTransaction, SubscriptionSummary,
} from '../../core/api/finance.api';
import { Frequency } from '../../core/api/planner.api';
import { ReferenceDataStore } from '../../core/api/reference.api';
import { WorkspaceService } from '../../core/workspace/workspace.service';
import { localDay, money, repeatLabel, shortDate } from '../../shared/format';
import { runWithToast } from '../../shared/run';
import { ToastService } from '../../shared/toast.service';
import { FinanceNav } from './finance-nav';

/** Which rules the list shows. */
export type RecurringView = 'all' | 'subscriptions' | 'other';

/**
 * finance recurring transactions and subscriptions: what subscriptions cost, what renews soon, and every rule
 * with pause, edit and delete. /finance/subscriptions opens it on the subscriptions view.
 */
@Component({
  selector: 'lh-recurring',
  imports: [FormsModule, FinanceNav],
  template: `
    <header class="page-head"><div class="grow"><h1>Recurring and subscriptions</h1>
      <p class="subtitle">Rent, salary, streaming: recorded for you on schedule.</p></div></header>
    <lh-finance-nav />

    <section class="card">
      <h2>Subscriptions</h2>
      @if (summary(); as s) {
        @for (t of s.totals; track t.currency) {
          <dl class="stats">
            <div><dt>Active ({{ t.currency }})</dt><dd>{{ t.count }}</dd></div>
            <div><dt>Per month</dt><dd>{{ money(t.monthlyCost, t.currency) }}</dd></div>
            <div><dt>Per year</dt><dd>{{ money(t.yearlyCost, t.currency) }}</dd></div>
          </dl>
        } @empty { <p class="muted">No active subscriptions. Mark a recurring expense as a subscription to track it here.</p> }
        @if (s.upcoming.length) {
          <h3>Renewing in the next {{ s.days }} days</h3>
          <ul class="plain">
            @for (u of s.upcoming; track u.recurringTransactionId) {
              <li class="inline"><span class="grow">{{ u.description }}</span>
                <span class="muted small">{{ shortDate(u.renewsOn) }}</span><strong>{{ money(u.amount, u.currency) }}</strong></li>
            }
          </ul>
        }
      }
    </section>

    <section class="card">
      <h2>Set up a recurring payment</h2>
      <form class="form" (ngSubmit)="create()">
        <div class="row">
          <label>Type
            <select name="type" [(ngModel)]="form.type" (ngModelChange)="form.categoryId = null; form.subscription = form.subscription && $event === 'EXPENSE'">
              <option value="EXPENSE">Expense</option><option value="INCOME">Income</option>
            </select>
          </label>
          <label class="grow">Description <input name="description" required maxlength="200" placeholder="Netflix" [(ngModel)]="form.description" /></label>
          <label>Amount <input name="amount" type="number" step="0.01" min="0.01" required [(ngModel)]="form.amount" /></label>
          <label>Currency
            <select name="currency" required [(ngModel)]="form.currency">
              @for (c of ref.currencies(); track c.code) { <option [value]="c.code">{{ ref.currencyLabel(c) }}</option> }
            </select>
          </label>
        </div>
        <div class="row">
          <label>Category
            <select name="categoryId" [(ngModel)]="form.categoryId">
              <option [ngValue]="null">None</option>
              @for (c of categoriesFor(form.type); track c.id) { <option [ngValue]="c.id">{{ c.name }}</option> }
            </select>
          </label>
          <label>{{ form.type === 'INCOME' ? 'Received by' : 'Paid by' }}
            <select name="payer" [(ngModel)]="form.payerUserId">
              @for (m of ws.members(); track m.userId) { <option [ngValue]="m.userId">{{ ws.name(m.userId) }}</option> }
            </select>
          </label>
          <label>Repeats
            <select name="frequency" [(ngModel)]="form.frequency">
              <option value="DAILY">Daily</option><option value="WEEKLY">Weekly</option>
              <option value="MONTHLY">Monthly</option><option value="YEARLY">Yearly</option>
            </select>
          </label>
          <label>Every <input name="interval" type="number" min="1" max="99" class="short" required [(ngModel)]="form.interval" /></label>
          <label>On or from <input name="startsOn" type="date" required [(ngModel)]="form.startsOn" /></label>
          <label>Until (optional) <input name="until" type="date" [min]="form.startsOn" [(ngModel)]="form.until" /></label>
        </div>
        @if (form.type === 'EXPENSE') {
          <div class="toggle-row">
            <label class="checkbox"><input type="checkbox" name="subscription" [(ngModel)]="form.subscription" /> This is a subscription</label>
            @if (form.subscription) {
              <label>Remind the payer
                <select name="reminder" [(ngModel)]="form.reminderDaysBefore">
                  <option [ngValue]="null">No reminder</option>
                  <option [ngValue]="1">1 day before</option><option [ngValue]="3">3 days before</option>
                  <option [ngValue]="7">1 week before</option>
                </select>
              </label>
            }
          </div>
        }
        <p class="hint">Each payment is recorded automatically on its day. A start date in the past only sets which day it falls on; earlier payments are not added.</p>
        <button class="button" [disabled]="busy()">Set up</button>
      </form>
    </section>

    <section class="card">
      <div class="row">
        <h2 class="grow">Recurring payments</h2>
      </div>
      <div class="tabs" role="tablist">
        <button role="tab" [class.active]="shown() === 'all'" (click)="view.set('all')">All</button>
        <button role="tab" [class.active]="shown() === 'subscriptions'" (click)="view.set('subscriptions')">Subscriptions</button>
        <button role="tab" [class.active]="shown() === 'other'" (click)="view.set('other')">Other</button>
      </div>
      <table class="table">
        <thead><tr><th>What</th><th>Schedule</th><th>Next</th><th>Paid by</th><th class="num">Amount</th><th class="num">Per month</th><th></th></tr></thead>
        <tbody>
          @for (r of visible(); track r.id) {
            <tr>
              <td>{{ r.description }}
                @if (r.subscription) { <span class="tag">Subscription</span> }
                @if (r.paused) { <span class="tag warn">Paused</span> }
                <div class="muted small">{{ categoryName(r.categoryId) }}{{ r.reminderDaysBefore ? ' · reminder ' + r.reminderDaysBefore + ' day' + (r.reminderDaysBefore > 1 ? 's' : '') + ' before' : '' }}</div>
              </td>
              <td>{{ repeatLabel(r) }}</td>
              <td>{{ r.paused ? '–' : r.nextRunOn ? shortDate(r.nextRunOn) : 'Ended' }}</td>
              <td>{{ ws.name(r.payerUserId) }}</td>
              <td class="num" [class.positive]="r.type === 'INCOME'">{{ r.type === 'INCOME' ? '+' : '−' }}{{ money(r.amount, r.currency) }}</td>
              <td class="num">{{ money(r.monthlyCost, r.currency) }}</td>
              <td class="actions">
                @if (canChange(r)) {
                  <button class="button ghost" (click)="togglePause(r)">{{ r.paused ? 'Resume' : 'Pause' }}</button>
                  <button class="button ghost" (click)="startEdit(r)">Edit</button>
                  <button class="button ghost danger" (click)="remove(r)">Delete</button>
                }
              </td>
            </tr>
            @if (editingId === r.id) {
              <tr><td colspan="7">
                <form class="form inline" (ngSubmit)="saveEdit(r)">
                  <label class="grow">Description <input name="editDescription" required maxlength="200" [(ngModel)]="edit.description" /></label>
                  <label>Amount <input name="editAmount" type="number" step="0.01" min="0.01" required [(ngModel)]="edit.amount" /></label>
                  <label>Category
                    <select name="editCategory" [(ngModel)]="edit.categoryId">
                      <option [ngValue]="null">None</option>
                      @for (c of categoriesFor(r.type); track c.id) { <option [ngValue]="c.id">{{ c.name }}</option> }
                    </select>
                  </label>
                  <label>Until <input name="editUntil" type="date" [min]="r.startsOn" [(ngModel)]="edit.until" /></label>
                  @if (r.type === 'EXPENSE') {
                    <label class="checkbox"><input type="checkbox" name="editSubscription" [(ngModel)]="edit.subscription" /> Subscription</label>
                    @if (edit.subscription) {
                      <label>Reminder
                        <select name="editReminder" [(ngModel)]="edit.reminderDaysBefore">
                          <option [ngValue]="null">None</option>
                          <option [ngValue]="1">1 day before</option><option [ngValue]="3">3 days before</option>
                          <option [ngValue]="7">1 week before</option>
                        </select>
                      </label>
                    }
                  }
                  <button class="button" [disabled]="busy()">Save</button>
                  <button type="button" class="button ghost" (click)="editingId = null">Cancel</button>
                </form>
              </td></tr>
            }
          } @empty { <tr><td colspan="7" class="muted">Nothing here yet.</td></tr> }
        </tbody>
      </table>
      <p class="hint">Changes apply from the next payment on; payments already recorded stay as they are.</p>
    </section>
  `,
})
export class Recurring implements OnInit {
  /** From the route's data: /finance/subscriptions opens on the subscriptions. */
  readonly initialView = input<RecurringView>('all');

  protected readonly ws = inject(WorkspaceService);
  protected readonly ref = inject(ReferenceDataStore);
  private readonly api = inject(FinanceApi);
  private readonly toasts = inject(ToastService);

  protected readonly rules = signal<RecurringTransaction[]>([]);
  protected readonly categories = signal<Category[]>([]);
  protected readonly summary = signal<SubscriptionSummary | null>(null);
  protected readonly busy = signal(false);
  protected readonly view = signal<RecurringView | null>(null);
  protected readonly shown = computed(() => this.view() ?? this.initialView());
  protected readonly visible = computed(() => this.rules().filter((r) =>
    this.shown() === 'all' || (this.shown() === 'subscriptions') === r.subscription));
  protected readonly money = money;
  protected readonly shortDate = shortDate;
  protected readonly repeatLabel = repeatLabel;

  protected form = this.emptyForm();
  protected editingId: string | null = null;
  protected edit = {
    description: '', amount: null as number | null, categoryId: null as string | null, until: '',
    subscription: false, reminderDaysBefore: null as number | null,
  };

  /** Loads currencies, categories, rules and the subscription summary. */
  async ngOnInit(): Promise<void> {
    await runWithToast(this.busy, this.toasts, async () => {
      const [, categories] = await Promise.all([this.ref.load(), this.api.categories(this.id), this.load()]);
      this.categories.set(categories.items);
    });
  }

  /** POST /finance/recurring-transactions. */
  protected async create(): Promise<void> {
    const body: CreateRecurring = {
      type: this.form.type, description: this.form.description, amount: Number(this.form.amount),
      currency: this.form.currency, categoryId: this.form.categoryId, payerUserId: this.form.payerUserId,
      subscription: this.form.type === 'EXPENSE' && this.form.subscription, frequency: this.form.frequency,
      interval: Number(this.form.interval) || 1, startsOn: this.form.startsOn, until: this.form.until || null,
      reminderDaysBefore: this.form.type === 'EXPENSE' && this.form.subscription ? this.form.reminderDaysBefore : null,
    };
    await runWithToast(this.busy, this.toasts, async () => {
      const rule = await this.api.createRecurring(this.id, body);
      this.form = this.emptyForm();
      this.toasts.success(`Set up. The first one is recorded on ${shortDate(rule.nextRunOn)}.`);
      await this.load();
    });
  }

  /** PATCH paused; resuming skips the payments missed while paused. */
  protected async togglePause(r: RecurringTransaction): Promise<void> {
    await runWithToast(this.busy, this.toasts, async () => {
      const updated = await this.api.updateRecurring(this.id, r.id, { paused: !r.paused });
      this.toasts.success(updated.paused ? `${r.description} paused.` : `${r.description} resumed; next on ${shortDate(updated.nextRunOn)}.`);
      await this.load();
    });
  }

  /** Opens the edit row for a rule. */
  protected startEdit(r: RecurringTransaction): void {
    this.editingId = this.editingId === r.id ? null : r.id;
    this.edit = {
      description: r.description, amount: r.amount, categoryId: r.categoryId, until: r.until ?? '',
      subscription: r.subscription, reminderDaysBefore: r.reminderDaysBefore,
    };
  }

  /** PATCH with every editable field; empty ones are cleared. */
  protected async saveEdit(r: RecurringTransaction): Promise<void> {
    const subscription = r.type === 'EXPENSE' && this.edit.subscription;
    const reminder = subscription ? this.edit.reminderDaysBefore : null;
    await runWithToast(this.busy, this.toasts, async () => {
      await this.api.updateRecurring(this.id, r.id, {
        description: this.edit.description, amount: Number(this.edit.amount), subscription,
        ...(this.edit.categoryId ? { categoryId: this.edit.categoryId } : { clearCategory: true }),
        ...(this.edit.until ? { until: this.edit.until } : { clearUntil: true }),
        ...(reminder ? { reminderDaysBefore: reminder } : { clearReminder: true }),
      });
      this.editingId = null;
      this.toasts.success('Recurring payment updated.');
      await this.load();
    });
  }

  /** DELETE after confirming; recorded transactions stay. */
  protected async remove(r: RecurringTransaction): Promise<void> {
    if (!confirm(`Stop "${r.description}"? Payments already recorded stay.`)) {
      return;
    }
    await runWithToast(this.busy, this.toasts, async () => {
      await this.api.deleteRecurring(this.id, r.id);
      this.toasts.success(`${r.description} stopped.`);
      await this.load();
    });
  }

  /** The creator, the payer, or an owner or admin may change a rule; the API checks it too. */
  protected canChange(r: RecurringTransaction): boolean {
    const me = this.ws.me()?.id;
    return r.createdByUserId === me || r.payerUserId === me || this.ws.isAdmin();
  }

  protected categoriesFor(type: EntryType): Category[] {
    return this.categories().filter((c) => c.type === type);
  }

  protected categoryName(id: string | null): string {
    return id ? this.categories().find((c) => c.id === id)?.name ?? 'Unknown category' : 'No category';
  }

  /** GET the rules and the subscription summary. */
  private async load(): Promise<void> {
    const [rules, summary] = await Promise.all([this.api.recurring(this.id), this.api.subscriptionSummary(this.id)]);
    this.rules.set(rules.items);
    this.summary.set(summary);
  }

  private emptyForm() {
    return {
      type: 'EXPENSE' as EntryType, description: '', amount: null as number | null, currency: this.ws.defaultCurrency(),
      categoryId: null as string | null, payerUserId: this.ws.me()?.id ?? null, frequency: 'MONTHLY' as Frequency,
      interval: 1, startsOn: localDay(new Date()), until: '', subscription: false, reminderDaysBefore: null as number | null,
    };
  }

  private get id(): string {
    return this.ws.current()!.id;
  }
}
