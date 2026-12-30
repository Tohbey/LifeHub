import { BOB, HOME } from './support/data';
import { expect, test } from './support/fixtures';

test.beforeEach(async ({ page }) => {
  await page.addInitScript((id) => localStorage.setItem('lifehub.workspaceId', id), HOME.id);
});

/** Today as YYYY-MM-DD in the browser's timezone (the same machine runs the browser). */
function today(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

test('creates a savings goal, adds money and celebrates reaching it', async ({ page, backend }) => {
  await page.goto('/finance/savings');

  await page.getByLabel('What for').fill('Summer holiday');
  await page.getByLabel('Target').fill('500');
  await page.getByRole('button', { name: 'Create goal' }).click();
  await expect(page.getByText('Savings goal created.')).toBeVisible();
  expect(backend.calls('POST', /\/savings-goals$/)[0].body).toEqual({
    name: 'Summer holiday', targetAmount: 500, currency: 'GBP', targetDate: null,
  });

  await page.getByRole('button', { name: 'Add money' }).click();
  await page.getByLabel('Amount to add').fill('500');
  await page.getByLabel('Note (optional)').fill('Bonus');
  await page.getByRole('button', { name: 'Add', exact: true }).click();

  await expect(page.getByText('"Summer holiday" has reached its target!')).toBeVisible();
  expect(backend.calls('POST', /\/contributions$/)[0].body).toEqual({ amount: 500, note: 'Bonus' });
  await expect(page.getByText('Reached', { exact: true })).toBeVisible();
  await expect(page.getByRole('progressbar', { name: 'Summer holiday progress' })).toHaveAttribute('aria-valuenow', '100');
});

test('a withdrawal is sent as a negative contribution', async ({ page, backend }) => {
  backend.goals = [{ id: 'goal-x', name: 'Car', targetAmount: 1000, savedAmount: 300, remaining: 700, currency: 'GBP',
    targetDate: null, percent: 30, monthlyNeeded: null, reachedAt: null, createdByUserId: backend.me.id, createdAt: '2026-11-01T00:00:00Z' }];
  await page.goto('/finance/savings/goal-x');

  await page.getByRole('button', { name: 'Withdraw' }).click();
  await page.getByLabel('Amount to take out').fill('50');
  await page.getByRole('button', { name: 'Withdraw' }).last().click();

  await expect(page.getByText(/Took out/)).toBeVisible();
  expect(backend.calls('POST', /\/goal-x\/contributions$/)[0].body.amount).toBe(-50);
});

test('the transaction form sets up a monthly subscription instead of recording once', async ({ page, backend }) => {
  await page.goto('/finance?new=1');

  await page.getByLabel('Description').fill('Netflix');
  await page.getByLabel('Amount').fill('10.99');
  await page.getByLabel('Repeat').selectOption('MONTHLY');
  await expect(page.getByLabel('Shared expense')).toHaveCount(0);
  await page.getByLabel('Subscription').check();
  await page.getByLabel('Remind').selectOption({ label: '3 days before' });
  await page.getByRole('button', { name: 'Set up' }).click();

  await expect(page.getByText(/Subscription set up\. The first one is recorded on/)).toBeVisible();
  expect(backend.calls('POST', /\/transactions$/)).toHaveLength(0);
  expect(backend.calls('POST', /\/finance\/recurring-transactions$/)[0].body).toEqual({
    type: 'EXPENSE', description: 'Netflix', amount: 10.99, currency: 'GBP', categoryId: null, payerUserId: backend.me.id,
    subscription: true, frequency: 'MONTHLY', interval: 1, startsOn: today(), until: null, reminderDaysBefore: 3,
  });
});

test('lists recurring payments, filters subscriptions and pauses one', async ({ page, backend }) => {
  const rule = (id: string, description: string, subscription: boolean) => ({
    id, type: 'EXPENSE', description, amount: 10, currency: 'GBP', categoryId: null, payerUserId: backend.me.id, subscription,
    frequency: 'MONTHLY', interval: 1, startsOn: '2026-01-15', until: null, nextRunOn: '2026-12-15', reminderDaysBefore: null,
    paused: false, monthlyCost: 10, lastTransactionId: null, createdByUserId: backend.me.id, createdAt: '2026-01-01T00:00:00Z',
  });
  backend.recurring = [rule('rule-rent', 'Rent', false), rule('rule-tv', 'Netflix', true)];
  backend.on('GET', /\/finance\/subscriptions\/summary$/, () => ({
    body: { totals: [{ currency: 'GBP', count: 1, monthlyCost: 10, yearlyCost: 120 }], days: 30,
      upcoming: [{ recurringTransactionId: 'rule-tv', description: 'Netflix', amount: 10, currency: 'GBP', renewsOn: '2026-12-15' }] },
  }));
  await page.goto('/finance/subscriptions');

  await expect(page.getByRole('tab', { name: 'Subscriptions' })).toHaveClass(/active/);
  await expect(page.getByRole('row', { name: /Netflix/ })).toBeVisible();
  await expect(page.getByRole('row', { name: /Rent/ })).toHaveCount(0);
  await expect(page.getByText('£120.00')).toBeVisible();

  await page.getByRole('tab', { name: 'All' }).click();
  await page.getByRole('row', { name: /Rent/ }).getByRole('button', { name: 'Pause' }).click();
  await expect(page.getByText('Rent paused.')).toBeVisible();
  expect(backend.calls('PATCH', /\/recurring-transactions\/rule-rent$/)[0].body).toEqual({ paused: true });
  await expect(page.getByRole('row', { name: /Rent/ })).toContainText('Paused');
});

test('reports show the trend chart, the category comparison and who owes whom', async ({ page, backend }) => {
  backend.on('GET', /\/finance\/reports\/monthly$/, () => ({
    body: { from: '2026-10', to: '2026-11', currencies: [{ currency: 'GBP', totalIncome: 2000, totalExpense: 900,
      averageIncome: 1000, averageExpense: 450, months: [
        { month: '2026-10', income: 1000, expense: 400, net: 600 }, { month: '2026-11', income: 1000, expense: 500, net: 500 }] }] },
  }));
  backend.on('GET', /\/finance\/reports\/categories$/, () => ({
    body: { from: '2026-11', to: '2026-11', previousFrom: '2026-10', previousTo: '2026-10', currencies: [{ currency: 'GBP',
      total: 150, previousTotal: 100, categories: [{ categoryId: 'cat-food', name: 'Food', amount: 150, previousAmount: 100,
        change: 50, changePercent: 50, sharePercent: 100 }] }] },
  }));
  backend.on('GET', /\/finance\/reports\/members$/, () => ({
    body: { from: '2026-11', to: '2026-11', currencies: [{ currency: 'GBP', members: [
      { userId: backend.me.id, paid: 120, share: 70, balance: 50, income: 0 },
      { userId: BOB.id, paid: 0, share: 50, balance: -50, income: 0 }] }] },
  }));
  await page.goto('/finance/reports');

  await expect(page.getByRole('group', { name: /Income and expense per month in GBP/ })).toBeVisible();
  const november = page.getByRole('img', { name: /income £1,000.00, expense £500.00/ });
  await november.focus();
  await expect(page.locator('.chart-tip')).toContainText('Net £500.00');
  await expect(page.getByRole('row', { name: /Food/ })).toContainText('+50% (+£50.00)');
  await expect(page.getByRole('row', { name: /Bob/ })).toContainText('Owes £50.00');
  expect(backend.calls('GET', /\/reports\/monthly$/)[0].query.get('from')).toMatch(/^\d{4}-\d{2}$/);
});

test('a repeating task needs a due date and sends its rule', async ({ page, backend }) => {
  await page.goto('/tasks?new=1');

  await page.getByLabel('Title').fill('Water the plants');
  await page.getByLabel('Repeat').selectOption('WEEKLY');
  await expect(page.getByRole('button', { name: 'Add task' })).toBeDisabled();
  const due = new Date(Date.now() + 86_400_000);
  const pad = (n: number) => String(n).padStart(2, '0');
  await page.getByLabel('Due').fill(`${due.getFullYear()}-${pad(due.getMonth() + 1)}-${pad(due.getDate())}T18:00`);
  await page.getByRole('button', { name: 'Add task' }).click();

  await expect(page.getByText('Task added.')).toBeVisible();
  expect(backend.calls('POST', /\/tasks$/)[0].body.recurrence).toEqual({ frequency: 'WEEKLY', interval: 1, until: null });
  await expect(page.getByRole('row', { name: /Water the plants/ })).toContainText('Weekly');

  await page.getByRole('button', { name: 'Stop repeating Water the plants' }).click();
  await expect(page.getByText('"Water the plants" no longer repeats.')).toBeVisible();
  expect(backend.calls('PATCH', /\/tasks\/task-\d+$/)[0].body).toEqual({ stopRepeating: true });
});

test('push settings explain when the server has push off', async ({ page }) => {
  await page.goto('/profile');
  await expect(page.getByText('Browser notifications are not set up on this LifeHub server yet.')).toBeVisible();
  await expect(page.getByRole('columnheader', { name: 'Push' })).toHaveCount(0);
});

test('with push on at the server, the Push column appears even where this browser cannot subscribe', async ({ page, backend }) => {
  backend.pushEnabled = true;
  backend.on('GET', /\/me\/notification-preferences$/, () => ({
    body: [{ type: 'BUDGET_ALERT', inApp: true, email: false, push: false }],
  }));
  backend.on('PUT', /\/me\/notification-preferences$/, (r) => ({ body: r.body.preferences }));
  await page.goto('/profile');

  // The dev server runs without the service worker, so this browser cannot subscribe.
  await expect(page.getByText(/This browser cannot show LifeHub notifications/)).toBeVisible();
  await page.getByRole('checkbox', { name: 'Push: Budget alert' }).check();
  await page.getByRole('button', { name: 'Save settings' }).click();
  await expect(page.getByText('Notification settings saved.')).toBeVisible();
  expect(backend.calls('PUT', /\/me\/notification-preferences$/)[0].body.preferences[0]).toEqual(
    { type: 'BUDGET_ALERT', inApp: true, email: false, push: true });
});

test('links from budget notifications open finance', async ({ page }) => {
  await page.goto('/finance/budgets/some-budget');
  await expect(page).toHaveURL(/\/finance$/);
  await expect(page.getByRole('heading', { name: 'Finance', level: 1 })).toBeVisible();
});
