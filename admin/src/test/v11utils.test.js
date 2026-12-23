import { describe, expect, it } from 'vitest';
import { describeRules, fromRules, rulesProblem, toRules } from '../utils/segments.js';
import { defaultRange, formatCell, periodLabel, toDateInput } from '../utils/reports.js';

describe('segment rules', () => {
  const blank = { minOrders: '', maxOrders: '', minSpend: '', maxSpend: '', orderedWithinDays: '', inactiveDays: '', joinedWithinDays: '', card: 'ANY', tierIds: [], outletId: '' };

  it('leaves out every empty condition', () => {
    expect(toRules(blank)).toEqual({});
    expect(toRules({ ...blank, minOrders: '3', minSpend: 25.5, card: 'NO', tierIds: ['t1'], outletId: 'o1' })).toEqual({
      minOrders: 3, minSpend: 25.5, hasMembershipCard: false, tierIds: ['t1'], orderedAtOutletId: 'o1',
    });
  });

  it('keeps a zero (customers who never ordered) instead of treating it as empty', () => {
    expect(toRules({ ...blank, maxOrders: 0 })).toEqual({ maxOrders: 0 });
    expect(toRules({ ...blank, maxOrders: '0' })).toEqual({ maxOrders: 0 });
  });

  it('round-trips between form values and rules', () => {
    const rules = { minOrders: 2, inactiveDays: 30, hasMembershipCard: true, tierIds: ['a', 'b'], orderedAtOutletId: 'o9' };
    expect(toRules(fromRules(rules))).toEqual(rules);
    expect(fromRules({}).card).toBe('ANY');
    expect(fromRules({ hasMembershipCard: false }).card).toBe('NO');
  });

  it('explains why rules cannot be saved', () => {
    expect(rulesProblem({})).toBe('Add at least one condition');
    expect(rulesProblem({ minOrders: 5, maxOrders: 2 })).toMatch(/minimum number of orders/);
    expect(rulesProblem({ minSpend: 50, maxSpend: 10 })).toMatch(/minimum spend/);
    expect(rulesProblem({ minOrders: 1, maxOrders: 1 })).toBeNull();
  });

  it('describes rules in plain words', () => {
    const tiers = [{ id: 't1', name: 'Gold' }];
    const outlets = [{ id: 'o1', name: 'MORI BKK1' }];
    expect(describeRules({ minOrders: 5 })).toBe('5+ orders');
    expect(describeRules({ maxOrders: 0 })).toBe('never ordered');
    expect(describeRules({ minOrders: 1, inactiveDays: 30, hasMembershipCard: true })).toBe('1+ orders · no order for 30 days · has a membership card');
    expect(describeRules({ tierIds: ['t1'], orderedAtOutletId: 'o1' }, { tiers, outlets })).toBe('tier Gold · ordered at MORI BKK1');
    expect(describeRules({ minSpend: 10, maxSpend: 20 })).toBe('spent $10.00–$20.00');
  });
});

describe('report helpers', () => {
  it('uses the last 30 days by default, today included', () => {
    expect(defaultRange(new Date(2026, 10, 16))).toEqual({ from: '2026-10-18', to: '2026-11-16' });
    expect(toDateInput(new Date(2026, 0, 5))).toBe('2026-01-05');
  });

  it('labels periods to match the grouping', () => {
    expect(periodLabel('2026-11-09', 'DAY')).toBe('9 Nov 2026');
    expect(periodLabel('2026-11-09', 'WEEK')).toBe('Week of 9 Nov 2026');
    expect(periodLabel('2026-11-01', 'MONTH')).toBe('Nov 2026');
    expect(periodLabel('2026-01-01', 'YEAR')).toBe('2026');
    expect(periodLabel('', 'DAY')).toBe('');
  });

  it('formats cells by column type', () => {
    expect(formatCell(1234, 'integer')).toBe('1,234');
    expect(formatCell(229, 'money')).toBe('$229.00');
    expect(formatCell(82.14, 'percent')).toBe('82.1%');
    expect(formatCell('MORI BKK1', 'text')).toBe('MORI BKK1');
    expect(formatCell(null, 'money')).toBe('');
    expect(formatCell(0, 'integer')).toBe('0');
  });
});
