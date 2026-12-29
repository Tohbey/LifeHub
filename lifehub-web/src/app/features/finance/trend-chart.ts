import { Component, DestroyRef, ElementRef, afterNextRender, computed, inject, input, signal } from '@angular/core';

import { monthLabel, money } from '../../shared/format';

export interface TrendMonth { month: string; income: number; expense: number; net: number; }

/** Bar geometry for one month: two thin bars side by side, rounded only at the data end. */
interface Column { month: TrendMonth; x: number; income: string; expense: string; hitX: number; }

/** The width drawn before the container is measured (and in tests without layout). */
const DEFAULT_WIDTH = 720;
const HEIGHT = 240;
const LEFT = 56;
const BOTTOM = 28;
const TOP = 8;

/**
 * Income against expense per month: grouped bars on one axis from a zero baseline, a recessive grid, a legend, and a
 * tooltip on hover or keyboard focus. The page shows the same numbers as a table for screen readers and printing.
 */
@Component({
  selector: 'lh-trend-chart',
  host: { style: 'display: block' },
  template: `
    <div class="legend" aria-hidden="true">
      <span><i class="swatch-income"></i> Income</span><span><i class="swatch-expense"></i> Expense</span>
    </div>
    <div class="chart">
      <svg [attr.viewBox]="'0 0 ' + width() + ' ' + height" role="group"
           [attr.aria-label]="'Income and expense per month in ' + currency() + '. Move through the months with Tab, or open the table view.'">
        @for (t of ticks(); track t.value) {
          <line class="grid-line" [attr.x1]="left" [attr.x2]="width()" [attr.y1]="t.y" [attr.y2]="t.y" />
          <text class="axis-label" [attr.x]="left - 8" [attr.y]="t.y + 4" text-anchor="end">{{ t.label }}</text>
        }
        @if (active() !== null) {
          <rect class="hover-band" [attr.x]="columns()[active()!].hitX" [attr.y]="top" [attr.width]="step()" [attr.height]="plotHeight" />
        }
        @for (c of columns(); track c.month.month; let i = $index) {
          <path class="bar-income" [attr.d]="c.income" />
          <path class="bar-expense" [attr.d]="c.expense" />
          @if (showLabel(i)) {
            <text class="axis-label" [attr.x]="c.x" [attr.y]="height - 8" text-anchor="middle">{{ short(c.month.month, i) }}</text>
          }
          <rect class="hit" role="img" [attr.x]="c.hitX" [attr.y]="top" [attr.width]="step()" [attr.height]="plotHeight" tabindex="0"
                [attr.aria-label]="describe(c.month)" (mouseenter)="active.set(i)" (mouseleave)="active.set(null)"
                (focus)="active.set(i)" (blur)="active.set(null)" />
        }
      </svg>
      @if (tip(); as t) {
        <div class="chart-tip" [style.left.%]="t.left" [style.top.%]="t.top">
          <strong>{{ label(t.month.month) }}</strong>
          Income {{ money(t.month.income, currency()) }}<br />
          Expense {{ money(t.month.expense, currency()) }}<br />
          Net {{ money(t.month.net, currency()) }}
        </div>
      }
    </div>
  `,
})
export class TrendChart {
  readonly months = input.required<TrendMonth[]>();
  readonly currency = input.required<string>();

  /** Drawn at the container's real width, so text stays at its CSS size on phones instead of shrinking. */
  protected readonly width = signal(DEFAULT_WIDTH);
  protected readonly height = HEIGHT;
  protected readonly left = LEFT;
  protected readonly top = TOP;
  protected readonly plotHeight = HEIGHT - BOTTOM - TOP;
  protected readonly active = signal<number | null>(null);
  protected readonly money = money;
  protected readonly label = monthLabel;

  /** A rounded axis maximum, so the grid lands on readable values. */
  protected readonly max = computed(() => niceMax(Math.max(0, ...this.months().flatMap((m) => [m.income, m.expense]))));

  protected readonly step = computed(() => (this.width() - LEFT) / Math.max(1, this.months().length));

  /** Gridlines on round values: quarters of a 1 or 2 maximum, fifths of 2.5, 5 or 10. */
  protected readonly ticks = computed(() => {
    const max = this.max();
    const lead = max / 10 ** Math.floor(Math.log10(max));
    const parts = lead === 1 || lead === 2 ? 4 : 5;
    return Array.from({ length: parts + 1 }, (_, i) => {
      const value = (max * i) / parts;
      return { value, y: this.y(value), label: compact(value, this.currency()) };
    });
  });

  protected readonly columns = computed<Column[]>(() => {
    const step = this.step();
    // Thin bars: each at most 18 units wide, with a 2-unit gap between the pair.
    const bar = Math.min(18, (step - 10) / 2);
    return this.months().map((m, i) => {
      const x = LEFT + step * i + step / 2;
      return {
        month: m, x, hitX: LEFT + step * i,
        income: barPath(x - bar - 1, bar, this.y(0), this.y(m.income)),
        expense: barPath(x + 1, bar, this.y(0), this.y(m.expense)),
      };
    });
  });

  /** Where the tooltip sits, as percentages of the chart box. */
  protected readonly tip = computed(() => {
    const i = this.active();
    const c = i === null ? null : this.columns()[i];
    if (!c) {
      return null;
    }
    const peak = Math.max(c.month.income, c.month.expense);
    return { month: c.month, left: (c.x / this.width()) * 100, top: (this.y(peak) / HEIGHT) * 100 };
  });

  private readonly destroyRef = inject(DestroyRef);

  constructor() {
    const host = inject(ElementRef<HTMLElement>).nativeElement as HTMLElement;
    afterNextRender(() => {
      const observer = new ResizeObserver(([entry]) => {
        const width = Math.round(entry.contentRect.width);
        if (width > 0) {
          this.width.set(Math.max(280, width));
        }
      });
      observer.observe(host);
      this.destroyRef.onDestroy(() => observer.disconnect());
    });
  }

  /** Month labels at least 56 units apart: every month when there is room, otherwise every second, third... */
  protected showLabel(i: number): boolean {
    const every = Math.max(1, Math.ceil(56 / this.step()));
    return i % every === 0;
  }

  /** "Nov", with the two-digit year on the first bar and on each January: "Jan 27". */
  protected short(month: string, i: number): string {
    const [y, m] = month.split('-').map(Number);
    const name = new Date(y, m - 1, 1).toLocaleDateString(undefined, { month: 'short' });
    return i === 0 || m === 1 ? `${name} ${String(y).slice(2)}` : name;
  }

  protected describe(m: TrendMonth): string {
    const c = this.currency();
    return `${monthLabel(m.month)}: income ${money(m.income, c)}, expense ${money(m.expense, c)}, net ${money(m.net, c)}`;
  }

  private y(value: number): number {
    const max = this.max() || 1;
    return TOP + this.plotHeight * (1 - value / max);
  }
}

/** A bar from the baseline up to {@code top}, with 4-unit rounded corners at the top only. Zero draws nothing. */
export function barPath(x: number, width: number, base: number, top: number): string {
  const h = base - top;
  if (h <= 0.5 || width <= 0) {
    return '';
  }
  const r = Math.min(4, width / 2, h);
  return `M${x},${base}V${top + r}Q${x},${top} ${x + r},${top}H${x + width - r}Q${x + width},${top} ${x + width},${top + r}V${base}Z`;
}

/** The smallest 1, 2, 2.5 or 5 times a power of ten at or above {@code value}. */
export function niceMax(value: number): number {
  if (value <= 0) {
    return 1;
  }
  const power = 10 ** Math.floor(Math.log10(value));
  return ([1, 2, 2.5, 5, 10].find((m) => m * power >= value) ?? 10) * power;
}

/** "£1.2K"-style axis labels. */
function compact(value: number, currency: string): string {
  try {
    return new Intl.NumberFormat(undefined, { style: 'currency', currency, notation: 'compact', maximumFractionDigits: 1 }).format(value);
  } catch {
    return String(Math.round(value));
  }
}
