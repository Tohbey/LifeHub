import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { Frequency, PlannerApi, Task, TaskStatus } from '../../core/api/planner.api';
import { WorkspaceService } from '../../core/workspace/workspace.service';
import { CreateForm } from '../../shared/create-form';
import { dateTime, repeatLabel, toInstant, toLocalInput } from '../../shared/format';
import { Icon } from '../../shared/icon';
import { runWithToast } from '../../shared/run';
import { ToastService } from '../../shared/toast.service';

/** planner tasks for the current workspace: create, assign, complete and reopen. */
@Component({
  selector: 'lh-tasks',
  imports: [FormsModule, Icon],
  template: `
    <header class="page-head">
      <div class="grow"><h1>Tasks</h1><p class="subtitle">A shared to-do list. Assign, finish and keep track.</p></div>
      @if (!form.isOpen()) { <button class="button" (click)="form.open()"><lh-icon name="plus" [size]="18" /> New task</button> }
    </header>
    @if (form.isOpen()) {
    <section class="card" data-create-form>
      <div class="card-head">
        <h2 class="grow">New task</h2>
        <button type="button" class="icon-button" (click)="form.close()" aria-label="Close the new task form"><lh-icon name="close" [size]="18" /></button>
      </div>
      <form class="form" (ngSubmit)="create()">
        <div class="row">
          <label class="grow">Title <input name="title" required maxlength="200" [(ngModel)]="title" /></label>
          <label>Assign to
            <select name="assignee" [(ngModel)]="assignee">
              <option [ngValue]="null">Nobody</option>
              @for (m of ws.members(); track m.userId) { <option [ngValue]="m.userId">{{ ws.name(m.userId) }}</option> }
            </select>
          </label>
          <label>Due <input name="due" type="datetime-local" [min]="minDue()" [required]="!!frequency" [(ngModel)]="due" /></label>
        </div>
        <div class="row">
          <label>Repeat
            <select name="frequency" [(ngModel)]="frequency">
              <option [ngValue]="null">Does not repeat</option>
              <option value="DAILY">Daily</option><option value="WEEKLY">Weekly</option>
              <option value="MONTHLY">Monthly</option><option value="YEARLY">Yearly</option>
            </select>
          </label>
          @if (frequency) {
            <label>Every <input name="interval" type="number" min="1" max="99" class="short" [(ngModel)]="interval" /></label>
            <label>Until (optional) <input name="until" type="date" [min]="due.slice(0, 10)" [(ngModel)]="until" /></label>
          }
        </div>
        @if (frequency) { <p class="hint">A repeating task needs a due date. Ticking it off adds the next one.</p> }
        <label>Notes <textarea name="description" rows="2" maxlength="2000" [(ngModel)]="description"></textarea></label>
        @if (dueInPast()) { <p class="hint error-text">The due date cannot be in the past.</p> }
        <button class="button" [disabled]="busy() || dueInPast() || (!!frequency && !due)">Add task</button>
      </form>
    </section>
    }

    <section class="card">
      <div class="row">
        <h2 class="grow">Task list</h2>
        <select name="status" aria-label="Filter by status" [(ngModel)]="status" (ngModelChange)="load()">
          <option value="OPEN">Open</option><option value="DONE">Done</option><option value="">All</option>
        </select>
        <label class="checkbox"><input type="checkbox" name="mine" [(ngModel)]="mine" (ngModelChange)="load()" /> Assigned to me</label>
      </div>
      @if (tasks().length) {
      <table class="table">
        <thead><tr><th><span class="sr-only">Done</span></th><th>Task</th><th>Assignee</th><th>Due</th><th></th></tr></thead>
        <tbody>
          @for (t of tasks(); track t.id) {
            <tr [class.done]="t.status === 'DONE'" [class.overdue]="isOverdue(t)">
              <td><input type="checkbox" [checked]="t.status === 'DONE'" (change)="toggle(t)" [attr.aria-label]="'Complete ' + t.title" /></td>
              <td>{{ t.title }}
                @if (t.recurrence) { <span class="tag">{{ repeatLabel(t.recurrence) }}</span> }
                @if (t.description) { <div class="muted small">{{ t.description }}</div> }
                @if (t.status === 'DONE') { <div class="muted small">Done by {{ ws.name(t.completedByUserId) }} {{ dateTime(t.completedAt) }}</div> }
              </td>
              <td>
                <select [ngModel]="t.assigneeUserId" (ngModelChange)="assign(t, $event)" [name]="'assign-' + t.id"
                        [attr.aria-label]="'Assignee of ' + t.title">
                  <option [ngValue]="null">Nobody</option>
                  @for (m of ws.members(); track m.userId) { <option [ngValue]="m.userId">{{ ws.name(m.userId) }}</option> }
                </select>
              </td>
              <td>{{ dateTime(t.dueAt) }}</td>
              <td class="actions">
                <span class="muted small">by {{ ws.name(t.createdByUserId) }}</span>
                @if (t.recurrence && t.status === 'OPEN') {
                  <button class="button ghost" (click)="stopRepeating(t)" [attr.aria-label]="'Stop repeating ' + t.title">Stop repeating</button>
                }
                @if (canDelete(t)) { <button class="button ghost danger" (click)="remove(t)" [attr.aria-label]="'Delete ' + t.title">Delete</button> }
              </td>
            </tr>
          }
        </tbody>
      </table>
      } @else {
        <p class="empty-line">{{ emptyText() }} @if (!form.isOpen()) { <button class="link-button" (click)="form.open()">Add a task</button> }</p>
      }
    </section>
  `,
})
export class Tasks implements OnInit {
  protected readonly ws = inject(WorkspaceService);
  private readonly api = inject(PlannerApi);
  private readonly toasts = inject(ToastService);

  protected readonly form = new CreateForm();
  protected readonly tasks = signal<Task[]>([]);
  protected readonly busy = signal(false);
  protected readonly dateTime = dateTime;
  protected title = '';
  protected description = '';
  protected assignee: string | null = null;
  protected due = '';
  protected frequency: Frequency | null = null;
  protected interval = 1;
  protected until = '';
  protected readonly repeatLabel = repeatLabel;
  protected status: TaskStatus | '' = 'OPEN';
  protected mine = false;

  /** Loads the open tasks. */
  ngOnInit(): void {
    void this.load();
  }

  /** GET /tasks with the filters. */
  protected async load(): Promise<void> {
    await runWithToast(this.busy, this.toasts, async () =>
      this.tasks.set((await this.api.tasks(this.id, this.status, this.mine)).items));
  }

  /** POST /tasks. */
  protected async create(): Promise<void> {
    await runWithToast(this.busy, this.toasts, async () => {
      await this.api.createTask(this.id, {
        title: this.title, description: this.description || undefined, assigneeUserId: this.assignee, dueAt: toInstant(this.due),
        recurrence: this.frequency ? { frequency: this.frequency, interval: Number(this.interval) || 1, until: this.until || null } : null,
      });
      this.title = '';
      this.description = '';
      this.due = '';
      this.frequency = null;
      this.interval = 1;
      this.until = '';
      this.toasts.success(this.assignee && this.assignee !== this.ws.me()?.id ? 'Task added; the assignee is notified.' : 'Task added.');
      await this.load();
    });
  }

  /** PATCH /tasks/{id} with status DONE or OPEN; finishing a repeating task adds its next occurrence. */
  protected async toggle(t: Task): Promise<void> {
    await runWithToast(this.busy, this.toasts, async () => {
      const updated = await this.api.updateTask(this.id, t.id, { status: t.status === 'DONE' ? 'OPEN' : 'DONE' });
      if (updated.status === 'DONE' && updated.recurrence) {
        this.toasts.success(updated.nextTaskId ? 'Done. The next one is on the list.' : 'Done. That was the last one in the series.');
      }
      await this.load();
    });
  }

  /** PATCH /tasks/{id} with stopRepeating: this one stays, no more are added. */
  protected async stopRepeating(t: Task): Promise<void> {
    await runWithToast(this.busy, this.toasts, async () => {
      await this.api.updateTask(this.id, t.id, { stopRepeating: true });
      this.toasts.success(`"${t.title}" no longer repeats.`);
      await this.load();
    });
  }

  /** PATCH /tasks/{id} with a new assignee, or unassign. */
  protected async assign(t: Task, userId: string | null): Promise<void> {
    await runWithToast(this.busy, this.toasts, async () => {
      await this.api.updateTask(this.id, t.id, userId ? { assigneeUserId: userId } : { unassign: true });
      this.toasts.success(userId ? `Assigned to ${this.ws.name(userId)}.` : 'Unassigned.');
      await this.load();
    });
  }

  /** The creator, or an owner or admin, may delete a task; the API checks it too. */
  protected canDelete(t: Task): boolean {
    return t.createdByUserId === this.ws.me()?.id || this.ws.isAdmin();
  }

  /** DELETE /tasks/{id}. */
  protected async remove(t: Task): Promise<void> {
    if (!confirm(`Delete "${t.title}"?`)) {
      return;
    }
    await runWithToast(this.busy, this.toasts, async () => {
      await this.api.deleteTask(this.id, t.id);
      this.toasts.success('Task deleted.');
      await this.load();
    });
  }

  /** The earliest due time the picker offers: now, to the minute. */
  protected minDue(): string {
    return toLocalInput(new Date());
  }

  /** True when the chosen due time is already in the past; the API refuses those too. */
  protected dueInPast(): boolean {
    return !!this.due && new Date(this.due).getTime() < Date.now() - 60_000;
  }

  /** What the empty list says, for the filters in use. */
  protected emptyText(): string {
    const who = this.mine ? ' assigned to you' : '';
    return this.status === 'OPEN' ? `Nothing open${who}.` : this.status === 'DONE' ? `No finished tasks${who} yet.` : `No tasks${who} yet.`;
  }

  /** True for an open task past its due time. */
  protected isOverdue(t: Task): boolean {
    return t.status === 'OPEN' && !!t.dueAt && new Date(t.dueAt) < new Date();
  }

  /** The current workspace's ID. */
  private get id(): string {
    return this.ws.current()!.id;
  }
}
