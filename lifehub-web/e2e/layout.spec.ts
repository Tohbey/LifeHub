import { HOME, PERSONAL } from './support/data';
import { expect, test } from './support/fixtures';

test('shows the user, the unread badge and every workspace in the switcher', async ({ page, backend }) => {
  backend.unread = 3;
  await page.goto('/');

  await expect(page.getByRole('banner').getByRole('link', { name: '3 unread notifications' })).toContainText('3');
  const switcher = page.getByRole('combobox', { name: 'Workspace' });
  await expect(switcher.locator('option')).toHaveText(['Personal (owner)', 'Fafowora Home (owner)']);
});

test('switching workspace loads that workspace and remembers it', async ({ page, backend }) => {
  await page.goto('/');
  await expect(page.getByText('Your personal workspace')).toBeVisible();

  await page.getByRole('combobox', { name: 'Workspace' }).selectOption(HOME.id);

  await expect(page.getByText('Fafowora Home: you are owner, 2 members')).toBeVisible();
  expect(backend.calls('GET', new RegExp(`/households/${HOME.id}/members$`))).not.toHaveLength(0);
  expect(backend.calls('GET', new RegExp(`/workspaces/${HOME.id}/finance/summary$`))).not.toHaveLength(0);
  expect(await page.evaluate(() => localStorage.getItem('lifehub.workspaceId'))).toBe(HOME.id);

  await page.reload();
  await expect(page.getByText('Fafowora Home: you are owner')).toBeVisible();
  expect(PERSONAL.id).not.toBe(HOME.id);
});

test('navigation reaches every page', async ({ page, isMobile }) => {
  await page.goto('/');
  // The sidebar ("Main") or, on phones, the bottom bar ("Main (mobile)"); pages may have their own navigation too.
  const nav = page.getByRole('navigation', { name: /^Main/ }).filter({ visible: true }).first();
  for (const [label, heading] of [['Finance', 'Finance'], ['Tasks', 'Tasks'], ['Calendar', 'Calendar'], ['Shopping', 'Shopping']]) {
    await nav.getByRole('link', { name: label }).click();
    await expect(page.getByRole('heading', { level: 1, name: heading })).toBeVisible();
  }
  if (!isMobile) {
    await nav.getByRole('link', { name: 'Household' }).click();
    await expect(page.getByRole('heading', { level: 1, name: 'Household' })).toBeVisible();
  }
});

test('the top bar fits the screen and Add works from it', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { level: 1, name: /Alice/ })).toBeVisible();

  // No sideways scrolling, on phones too, where Add shrinks to a + icon but keeps its name.
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  await page.getByRole('banner').locator('summary', { hasText: 'Add' }).click();
  await page.getByRole('navigation', { name: 'Add' }).getByRole('link', { name: 'Event' }).click();
  await expect(page.getByRole('heading', { level: 1, name: 'Calendar' })).toBeVisible();
});

test('the finance pages fit the screen', async ({ page }) => {
  for (const [path, heading] of [['/finance/savings', 'Savings goals'], ['/finance/recurring', 'Recurring and subscriptions'],
    ['/finance/reports', 'Reports']]) {
    await page.goto(path);
    await expect(page.getByRole('heading', { level: 1, name: heading })).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), path).toBe(true);
  }
});

test('the account menu reaches the pages the bottom bar has no room for', async ({ page, isMobile }) => {
  test.skip(!isMobile, 'Phones only: wide screens have the sidebar.');
  await page.goto('/');

  await page.getByLabel('Account and more pages').click();
  const more = page.getByRole('navigation', { name: 'More' });
  await expect(more.getByRole('link')).toHaveText(['Meals', 'Notes', 'Household', 'Audit log', 'Profile']);
  await expect(page.getByRole('button', { name: 'Sign out' })).toBeVisible();
  await more.getByRole('link', { name: 'Household' }).click();
  await expect(page.getByRole('heading', { level: 1, name: 'Household' })).toBeVisible();
  await expect(more).toBeHidden();
});

test('Add opens the form on the page it goes to, and it can be closed and opened again', async ({ page }) => {
  await page.goto('/tasks');
  await expect(page.getByLabel('Title')).toBeHidden();

  for (let i = 0; i < 2; i++) {
    await page.getByRole('banner').locator('summary', { hasText: 'Add' }).click();
    await page.getByRole('navigation', { name: 'Add' }).getByRole('link', { name: 'Task' }).click();
    await expect(page.getByLabel('Title')).toBeFocused();
    await page.getByRole('button', { name: 'Close the new task form' }).click();
    await expect(page.getByLabel('Title')).toBeHidden();
  }
});
