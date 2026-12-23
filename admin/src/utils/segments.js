import { money } from './format.js';

const isBlank = (v) => v === '' || v === null || v === undefined;
const toNumber = (v) => (isBlank(v) ? undefined : Number(v));

/** Form values (strings from inputs) -> the rules object the API expects, leaving out every empty condition. */
export function toRules(values) {
  const rules = {
    minOrders: toNumber(values.minOrders),
    maxOrders: toNumber(values.maxOrders),
    minSpend: toNumber(values.minSpend),
    maxSpend: toNumber(values.maxSpend),
    orderedWithinDays: toNumber(values.orderedWithinDays),
    inactiveDays: toNumber(values.inactiveDays),
    joinedWithinDays: toNumber(values.joinedWithinDays),
    hasMembershipCard: values.card === 'YES' ? true : values.card === 'NO' ? false : undefined,
    tierIds: values.tierIds?.length ? values.tierIds : undefined,
    orderedAtOutletId: values.outletId ? values.outletId : undefined,
  };
  return Object.fromEntries(Object.entries(rules).filter(([, v]) => v !== undefined));
}

/** Stored rules -> form values. */
export function fromRules(rules = {}) {
  const text = (v) => (v === null || v === undefined ? '' : String(v));
  return {
    minOrders: text(rules.minOrders),
    maxOrders: text(rules.maxOrders),
    minSpend: text(rules.minSpend),
    maxSpend: text(rules.maxSpend),
    orderedWithinDays: text(rules.orderedWithinDays),
    inactiveDays: text(rules.inactiveDays),
    joinedWithinDays: text(rules.joinedWithinDays),
    card: rules.hasMembershipCard === true ? 'YES' : rules.hasMembershipCard === false ? 'NO' : 'ANY',
    tierIds: rules.tierIds ?? [],
    outletId: rules.orderedAtOutletId ?? '',
  };
}

/** Why a set of rules cannot be saved, or null when it can (mirrors the server's checks). */
export function rulesProblem(rules) {
  if (Object.keys(rules).length === 0) return 'Add at least one condition';
  if (rules.minOrders !== undefined && rules.maxOrders !== undefined && rules.minOrders > rules.maxOrders) {
    return 'The minimum number of orders is above the maximum';
  }
  if (rules.minSpend !== undefined && rules.maxSpend !== undefined && rules.minSpend > rules.maxSpend) {
    return 'The minimum spend is above the maximum';
  }
  return null;
}

/** One readable line per condition, for the segment list. */
export function describeRules(rules = {}, { tiers = [], outlets = [] } = {}) {
  const parts = [];
  if (rules.minOrders !== undefined && rules.maxOrders !== undefined) parts.push(`${rules.minOrders}–${rules.maxOrders} orders`);
  else if (rules.minOrders !== undefined) parts.push(`${rules.minOrders}+ orders`);
  else if (rules.maxOrders !== undefined) parts.push(rules.maxOrders === 0 ? 'never ordered' : `up to ${rules.maxOrders} orders`);
  if (rules.minSpend !== undefined && rules.maxSpend !== undefined) parts.push(`spent ${money(rules.minSpend)}–${money(rules.maxSpend)}`);
  else if (rules.minSpend !== undefined) parts.push(`spent ${money(rules.minSpend)}+`);
  else if (rules.maxSpend !== undefined) parts.push(`spent up to ${money(rules.maxSpend)}`);
  if (rules.orderedWithinDays !== undefined) parts.push(`ordered in the last ${rules.orderedWithinDays} days`);
  if (rules.inactiveDays !== undefined) parts.push(`no order for ${rules.inactiveDays} days`);
  if (rules.joinedWithinDays !== undefined) parts.push(`joined in the last ${rules.joinedWithinDays} days`);
  if (rules.hasMembershipCard === true) parts.push('has a membership card');
  if (rules.hasMembershipCard === false) parts.push('no membership card');
  if (rules.tierIds?.length) {
    const names = rules.tierIds.map((id) => tiers.find((t) => t.id === id)?.name ?? 'a tier');
    parts.push(`tier ${names.join(' or ')}`);
  }
  if (rules.orderedAtOutletId) parts.push(`ordered at ${outlets.find((o) => o.id === rules.orderedAtOutletId)?.name ?? 'an outlet'}`);
  return parts.join(' · ');
}
