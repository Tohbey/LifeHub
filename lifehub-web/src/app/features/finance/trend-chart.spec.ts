import { barPath, niceMax } from './trend-chart';

describe('trend chart geometry', () => {
  it('rounds the axis up to 1, 2, 2.5 or 5 times a power of ten', () => {
    expect(niceMax(0)).toBe(1);
    expect(niceMax(830)).toBe(1000);
    expect(niceMax(1200)).toBe(2000);
    expect(niceMax(2400)).toBe(2500);
    expect(niceMax(4100)).toBe(5000);
  });

  it('draws nothing for zero and rounds only the top of a bar', () => {
    expect(barPath(10, 12, 200, 200)).toBe('');
    const d = barPath(10, 12, 200, 100);
    expect(d.startsWith('M10,200V104')).toBe(true);
    expect(d.endsWith('V200Z')).toBe(true);
  });
});
