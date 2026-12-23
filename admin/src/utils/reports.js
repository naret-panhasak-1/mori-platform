import { money } from './format.js';

/** The reports the Reports page offers. outlet = the report can be limited to one outlet; period = grouped by time. */
export const REPORTS = [
  { key: 'sales', label: 'Sales', outlet: true, period: true },
  { key: 'sales-by-outlet', label: 'Sales by outlet', outlet: false, period: false },
  { key: 'sales-by-product', label: 'Sales by product', outlet: true, period: false },
  { key: 'orders', label: 'Orders (Pickup vs Self Order, cancelled)', outlet: true, period: true },
  { key: 'customers', label: 'Customers', outlet: false, period: true },
  { key: 'loyalty', label: 'Loyalty (points and Reward Bubbles)', outlet: false, period: true },
  { key: 'promotions', label: 'Promotions', outlet: true, period: false },
];

export const GRANULARITIES = [
  { value: 'DAY', label: 'Day' },
  { value: 'WEEK', label: 'Week' },
  { value: 'MONTH', label: 'Month' },
  { value: 'YEAR', label: 'Year' },
];

const pad = (n) => String(n).padStart(2, '0');
export const toDateInput = (date) => `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;

/** The default range: the last 30 days up to and including today (browser's local date). */
export function defaultRange(now = new Date()) {
  const from = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 29);
  return { from: toDateInput(from), to: toDateInput(now) };
}

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

/** "2026-11-09" -> a label that fits the grouping: the day, "Week of 9 Nov 2026", "Nov 2026" or "2026". */
export function periodLabel(iso, granularity) {
  if (!iso) return '';
  const [year, month, day] = iso.split('-').map(Number);
  switch (granularity) {
    case 'WEEK':
      return `Week of ${day} ${MONTHS[month - 1]} ${year}`;
    case 'MONTH':
      return `${MONTHS[month - 1]} ${year}`;
    case 'YEAR':
      return String(year);
    default:
      return `${day} ${MONTHS[month - 1]} ${year}`;
  }
}

/** Shows a report cell according to its column type. */
export function formatCell(value, type, granularity) {
  if (value === null || value === undefined || value === '') return '';
  switch (type) {
    case 'date':
      return periodLabel(String(value), granularity);
    case 'integer':
      return Number(value).toLocaleString('en-US');
    case 'money':
      return money(value);
    case 'percent':
      return `${Number(value).toFixed(1)}%`;
    default:
      return String(value);
  }
}
