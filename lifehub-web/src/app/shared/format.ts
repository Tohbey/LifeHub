/** Formatting helpers shared by the feature pages. */

/** "£120.00" in the user's locale. */
export function money(amount: number | string, currency: string): string {
  try {
    return new Intl.NumberFormat(undefined, { style: 'currency', currency }).format(Number(amount));
  } catch {
    return `${amount} ${currency}`;
  }
}

/** A readable local date and time, or "–". */
export function dateTime(iso: string | null | undefined): string {
  return iso ? new Date(iso).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' }) : '–';
}

/** Turns a <input type="datetime-local"> value into an ISO instant, or undefined when empty. */
export function toInstant(local: string): string | undefined {
  return local ? new Date(local).toISOString() : undefined;
}

/** The value for a <input type="datetime-local"> from an instant. */
export function toLocalInput(iso: string | Date): string {
  const d = typeof iso === 'string' ? new Date(iso) : iso;
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

/** The unit word for a repeat frequency. */
const UNITS = { DAILY: 'day', WEEKLY: 'week', MONTHLY: 'month', YEARLY: 'year' } as const;

/** "Weekly", "Every 2 months", "Monthly until 2027-06-30". */
export function repeatLabel(r: { frequency: keyof typeof UNITS; interval: number; until?: string | null }): string {
  const base = r.interval === 1
    ? r.frequency.charAt(0) + r.frequency.slice(1).toLowerCase()
    : `Every ${r.interval} ${UNITS[r.frequency]}s`;
  return r.until ? `${base} until ${shortDate(r.until)}` : base;
}

/** A local day (YYYY-MM-DD) as "15 Dec 2026", read as a calendar date so no timezone shifts it. */
export function shortDate(day: string | null | undefined): string {
  if (!day) {
    return '–';
  }
  const [y, m, d] = day.split('-').map(Number);
  return new Date(y, m - 1, d).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });
}

/** A month (YYYY-MM) as "Nov 2026". */
export function monthLabel(month: string): string {
  const [y, m] = month.split('-').map(Number);
  return new Date(y, m - 1, 1).toLocaleDateString(undefined, { month: 'short', year: 'numeric' });
}

/** The local day of an instant or a datetime-local value, as YYYY-MM-DD. */
export function localDay(value: string | Date): string {
  const d = typeof value === 'string' ? new Date(value) : value;
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

/** The current local month as YYYY-MM, moved by {@code offset} months. */
export function localMonth(offset = 0, from = new Date()): string {
  const d = new Date(from.getFullYear(), from.getMonth() + offset, 1);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
}
