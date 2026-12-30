import { Component } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

/** Links between the finance pages, shown under each page's heading. */
@Component({
  selector: 'lh-finance-nav',
  imports: [RouterLink, RouterLinkActive],
  template: `
    <nav class="subnav" aria-label="Finance">
      <a routerLink="/finance" routerLinkActive="active" [routerLinkActiveOptions]="{ exact: true }">Money in and out</a>
      <a routerLink="/finance/savings" routerLinkActive="active">Savings goals</a>
      <a routerLink="/finance/recurring" routerLinkActive="active">Recurring and subscriptions</a>
      <a routerLink="/finance/reports" routerLinkActive="active">Reports</a>
    </nav>
  `,
})
export class FinanceNav {}
