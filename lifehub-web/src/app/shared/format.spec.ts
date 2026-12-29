import { dateTime, localDay, localMonth, money, repeatLabel, toInstant, toLocalInput } from './format';

describe('format helpers', () => {
  it('formats money with the currency symbol', () => {
    expect(money(120, 'GBP')).toContain('120.00');
    expect(money(120, 'GBP')).toContain('£');
  });

  it('falls back to a plain amount for an unknown currency code', () => {
    expect(money(5, 'NOT-A-CODE')).toBe('5 NOT-A-CODE');
  });

  it('round-trips a local date-time input through an instant', () => {
    const local = '2026-11-20T18:30';
    expect(toLocalInput(toInstant(local)!)).toBe(local);
    expect(toInstant('')).toBeUndefined();
  });

  it('shows a dash for a missing date', () => {
    expect(dateTime(null)).toBe('–');
    expect(dateTime('2026-11-20T18:30:00Z')).not.toBe('–');
  });
});

describe('repeat and month helpers', () => {
  it('labels a schedule', () => {
    expect(repeatLabel({ frequency: 'WEEKLY', interval: 1 })).toBe('Weekly');
    expect(repeatLabel({ frequency: 'MONTHLY', interval: 3, until: null })).toBe('Every 3 months');
    expect(repeatLabel({ frequency: 'YEARLY', interval: 1, until: '2027-06-30' })).toMatch(/^Yearly until .*2027/);
  });

  it('moves between local months, across a year end', () => {
    expect(localMonth(0, new Date(2026, 10, 22))).toBe('2026-11');
    expect(localMonth(2, new Date(2026, 10, 22))).toBe('2027-01');
    expect(localMonth(-11, new Date(2026, 10, 22))).toBe('2025-12');
  });

  it('takes the local day of a date-time', () => {
    expect(localDay('2026-11-22T23:30')).toBe('2026-11-22');
  });
});
