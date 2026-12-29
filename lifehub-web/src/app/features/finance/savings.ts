import { Component, OnInit, inject, input, signal } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { FormsModule } from '@angular/forms';

import { FinanceApi, SavingsContribution, SavingsGoal } from '../../core/api/finance.api';
import { ReferenceDataStore } from '../../core/api/reference.api';
import { WorkspaceService } from '../../core/workspace/workspace.service';
import { dateTime, localDay, money, shortDate } from '../../shared/format';
import { runWithToast } from '../../shared/run';
import { ToastService } from '../../shared/toast.service';
import { FinanceNav } from './finance-nav';

/** What a goal row is showing below its progress: nothing, the add/withdraw form, the edit form or the history. */
type Panel = 'none' | 'add' | 'withdraw' | 'edit' | 'history';

/** finance savings goals: progress, contributions and withdrawals. /finance/savings/:goalId highlights one goal. */
@Component({
  selector: 'lh-savings',
  imports: [FormsModule, NgTemplateOutlet, FinanceNav],
  template: `
    <header class="page-head"><div class="grow"><h1>Savings goals</h1><p class="subtitle">Put money aside together and watch it add up.</p></div></header>
    <lh-finance-nav />

    <section class="card">
      <h2>New goal</h2>
      <form class="form" (ngSubmit)="create()">
        <div class="row">
          <label class="grow">What for <input name="name" required maxlength="100" placeholder="Summer holiday" [(ngModel)]="form.name" /></label>
          <label>Target <input name="target" type="number" step="0.01" min="0.01" required [(ngModel)]="form.targetAmount" /></label>
          <label>Currency
            <select name="currency" required [(ngModel)]="form.currency">
              @for (c of ref.currencies(); track c.code) { <option [value]="c.code">{{ ref.currencyLabel(c) }}</option> }
            </select>
          </label>
          <label>By (optional) <input name="targetDate" type="date" [min]="today" [(ngModel)]="form.targetDate" /></label>
        </div>
        <button class="button" [disabled]="busy()">Create goal</button>
      </form>
    </section>

    <section class="card">
      <h2>Goals</h2>
      @for (g of goals(); track g.id) {
        <article class="goal" [class.highlight]="g.id === goalId()" [id]="'goal-' + g.id">
          <div class="row">
            <div class="grow">
              <strong>{{ g.name }}</strong>
              @if (g.reachedAt) { <span class="tag success">Reached</span> }
              <div class="muted small">
                {{ money(g.savedAmount, g.currency) }} of {{ money(g.targetAmount, g.currency) }}
                @if (g.targetDate) { · by {{ shortDate(g.targetDate) }} }
              </div>
            </div>
            <strong>{{ g.percent }}%</strong>
          </div>
          <div class="bar" role="progressbar" [attr.aria-valuenow]="g.percent" aria-valuemin="0" aria-valuemax="100"
               [attr.aria-label]="g.name + ' progress'">
            <span [style.width.%]="g.percent" [class.done]="g.percent >= 100"></span>
          </div>
          <p class="hint">
            @if (g.remaining > 0) {
              {{ money(g.remaining, g.currency) }} to go.
              @if (g.monthlyNeeded) { Save {{ money(g.monthlyNeeded, g.currency) }} a month to get there in time. }
            } @else { Target reached{{ g.reachedAt ? ' on ' + dateTime(g.reachedAt) : '' }}. }
          </p>
          <div class="row">
            <button class="button" (click)="show(g, 'add')">Add money</button>
            <button class="button ghost" (click)="show(g, 'withdraw')" [disabled]="g.savedAmount <= 0">Withdraw</button>
            <button class="button ghost" (click)="show(g, 'history')">History</button>
            @if (canChange(g)) {
              <button class="button ghost" (click)="show(g, 'edit')">Edit</button>
              <button class="button ghost danger" (click)="remove(g)">Delete</button>
            }
          </div>

          @if (openId === g.id) {
            @switch (panel) {
              @case ('add') { <ng-container *ngTemplateOutlet="move; context: { $implicit: g }" /> }
              @case ('withdraw') { <ng-container *ngTemplateOutlet="move; context: { $implicit: g }" /> }
              @case ('edit') {
                <form class="form inline" (ngSubmit)="saveEdit(g)">
                  <label>Name <input name="editName" required maxlength="100" [(ngModel)]="edit.name" /></label>
                  <label>Target <input name="editTarget" type="number" step="0.01" min="0.01" required [(ngModel)]="edit.targetAmount" /></label>
                  <label>By <input name="editDate" type="date" [(ngModel)]="edit.targetDate" /></label>
                  <button class="button" [disabled]="busy()">Save</button>
                  <button type="button" class="button ghost" (click)="close()">Cancel</button>
                </form>
              }
              @case ('history') {
                <ul class="plain">
                  @for (c of history(); track c.id) {
                    <li class="inline">
                      <span class="grow">{{ ws.name(c.userId) }}{{ c.note ? ' · ' + c.note : '' }}
                        <span class="muted small">{{ dateTime(c.createdAt) }}</span></span>
                      <span [class.positive]="c.amount > 0" [class.negative]="c.amount < 0">
                        {{ c.amount > 0 ? '+' : '−' }}{{ money(abs(c.amount), g.currency) }}</span>
                    </li>
                  } @empty { <li class="muted">Nothing added yet.</li> }
                </ul>
              }
            }
          }
        </article>
      } @empty {
        <div class="empty"><p class="muted">No savings goals yet. Create one above.</p></div>
      }
    </section>

    <ng-template #move let-g>
      <form class="form inline" (ngSubmit)="contribute(g)">
        <label>{{ panel === 'add' ? 'Amount to add' : 'Amount to take out' }}
          <input name="moveAmount" type="number" step="0.01" min="0.01" [max]="panel === 'withdraw' ? g.savedAmount : null" required [(ngModel)]="moveAmount" />
        </label>
        <label class="grow">Note (optional) <input name="moveNote" maxlength="200" [(ngModel)]="moveNote" /></label>
        <button class="button" [disabled]="busy()">{{ panel === 'add' ? 'Add' : 'Withdraw' }}</button>
        <button type="button" class="button ghost" (click)="close()">Cancel</button>
      </form>
    </ng-template>
  `,
})
export class Savings implements OnInit {
  /** From the route /finance/savings/:goalId, for links in notifications. */
  readonly goalId = input<string | undefined>();

  protected readonly ws = inject(WorkspaceService);
  protected readonly ref = inject(ReferenceDataStore);
  private readonly api = inject(FinanceApi);
  private readonly toasts = inject(ToastService);

  protected readonly goals = signal<SavingsGoal[]>([]);
  protected readonly history = signal<SavingsContribution[]>([]);
  protected readonly busy = signal(false);
  protected readonly money = money;
  protected readonly dateTime = dateTime;
  protected readonly shortDate = shortDate;
  protected readonly abs = Math.abs;
  protected readonly today = localDay(new Date());

  protected form = this.emptyForm();
  protected openId: string | null = null;
  protected panel: Panel = 'none';
  protected moveAmount: number | null = null;
  protected moveNote = '';
  protected edit = { name: '', targetAmount: null as number | null, targetDate: '' };

  /** Loads the currencies and the goals, then scrolls to a highlighted goal. */
  async ngOnInit(): Promise<void> {
    await runWithToast(this.busy, this.toasts, async () => {
      await Promise.all([this.ref.load(), this.load()]);
    });
    const id = this.goalId();
    if (id) {
      setTimeout(() => document.getElementById('goal-' + id)?.scrollIntoView({ behavior: 'smooth', block: 'center' }));
    }
  }

  /** POST /savings-goals. */
  protected async create(): Promise<void> {
    await runWithToast(this.busy, this.toasts, async () => {
      await this.api.createSavingsGoal(this.id, {
        name: this.form.name, targetAmount: Number(this.form.targetAmount), currency: this.form.currency,
        targetDate: this.form.targetDate || null,
      });
      this.form = this.emptyForm();
      this.toasts.success('Savings goal created.');
      await this.load();
    });
  }

  /** Opens a panel under a goal, or closes it when it is already open. */
  protected async show(g: SavingsGoal, panel: Panel): Promise<void> {
    if (this.openId === g.id && this.panel === panel) {
      this.close();
      return;
    }
    this.openId = g.id;
    this.panel = panel;
    this.moveAmount = null;
    this.moveNote = '';
    if (panel === 'edit') {
      this.edit = { name: g.name, targetAmount: g.targetAmount, targetDate: g.targetDate ?? '' };
    } else if (panel === 'history') {
      this.history.set([]);
      await runWithToast(this.busy, this.toasts, async () => this.history.set((await this.api.contributions(this.id, g.id)).items));
    }
  }

  /** Closes the open panel. */
  protected close(): void {
    this.openId = null;
    this.panel = 'none';
  }

  /** POST /contributions: positive to add, negative to withdraw. */
  protected async contribute(g: SavingsGoal): Promise<void> {
    const amount = Number(this.moveAmount) * (this.panel === 'withdraw' ? -1 : 1);
    await runWithToast(this.busy, this.toasts, async () => {
      const updated = await this.api.contribute(this.id, g.id, { amount, note: this.moveNote || undefined });
      this.toasts.success(updated.reachedAt && !g.reachedAt ? `"${g.name}" has reached its target!`
        : amount > 0 ? `Added ${money(amount, g.currency)}.` : `Took out ${money(-amount, g.currency)}.`);
      this.close();
      await this.load();
    });
  }

  /** PATCH /savings-goals/{id}. */
  protected async saveEdit(g: SavingsGoal): Promise<void> {
    await runWithToast(this.busy, this.toasts, async () => {
      await this.api.updateSavingsGoal(this.id, g.id, {
        name: this.edit.name, targetAmount: Number(this.edit.targetAmount),
        ...(this.edit.targetDate ? { targetDate: this.edit.targetDate } : { clearTargetDate: true }),
      });
      this.close();
      this.toasts.success('Goal updated.');
      await this.load();
    });
  }

  /** DELETE /savings-goals/{id} after confirming. */
  protected async remove(g: SavingsGoal): Promise<void> {
    if (!confirm(`Delete "${g.name}" and its history?`)) {
      return;
    }
    await runWithToast(this.busy, this.toasts, async () => {
      await this.api.deleteSavingsGoal(this.id, g.id);
      this.toasts.success('Goal deleted.');
      await this.load();
    });
  }

  /** The creator, or an owner or admin, may change a goal; the API checks it too. */
  protected canChange(g: SavingsGoal): boolean {
    return g.createdByUserId === this.ws.me()?.id || this.ws.isAdmin();
  }

  private async load(): Promise<void> {
    this.goals.set((await this.api.savingsGoals(this.id)).items);
  }

  private emptyForm() {
    return { name: '', targetAmount: null as number | null, currency: this.ws.defaultCurrency(), targetDate: '' };
  }

  private get id(): string {
    return this.ws.current()!.id;
  }
}
