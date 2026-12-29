import { afterNextRender, DestroyRef, inject, Injector, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';

/**
 * The "New …" form on a list page. Pages show their list first and keep the form closed until it is asked for:
 * by the page's "New …" button, by an Edit button, or by arriving with ?new=1 (the top bar's Add menu and the
 * dashboard's empty-state links). Opening it moves focus to its first field, inside the element marked
 * data-create-form.
 */
export class CreateForm {
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly injector = inject(Injector);
  private readonly state = signal(false);

  /** True while the form is showing. */
  readonly isOpen = this.state.asReadonly();

  constructor() {
    this.route.queryParamMap.pipe(takeUntilDestroyed(inject(DestroyRef))).subscribe((params) => {
      if (params.has('new')) {
        this.open();
      }
    });
  }

  /** Shows the form and focuses its first field. */
  open(): void {
    this.state.set(true);
    afterNextRender(() => {
      const form = document.querySelector<HTMLElement>('[data-create-form]');
      form?.scrollIntoView({ block: 'nearest' });
      form?.querySelector<HTMLElement>('input:not([type="checkbox"]):not([disabled]), select:not([disabled]), textarea')?.focus();
    }, { injector: this.injector });
  }

  /** Hides the form, and drops ?new from the address so the Add menu can open it again. */
  close(): void {
    this.state.set(false);
    if (this.route.snapshot.queryParamMap.has('new')) {
      void this.router.navigate([], { relativeTo: this.route, queryParams: { new: null }, queryParamsHandling: 'merge', replaceUrl: true });
    }
  }

  /** Opens a closed form, closes an open one. */
  toggle(): void {
    if (this.state()) {
      this.close();
    } else {
      this.open();
    }
  }
}
