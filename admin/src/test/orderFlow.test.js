import { describe, expect, it } from 'vitest';
import { adminNextStatuses, canRefund, kitchenActions } from '../utils/orderFlow.js';

describe('order flow', () => {
  it('lets admins move forward but never set PAID or REFUNDED directly', () => {
    expect(adminNextStatuses('PAID')).toEqual(['ACCEPTED', 'CANCELLED']);
    expect(adminNextStatuses('PENDING_PAYMENT')).toEqual(['CANCELLED']);
    expect(adminNextStatuses('COMPLETED')).toEqual([]);
  });

  it('only offers refunds for orders that were paid', () => {
    expect(canRefund('PAID')).toBe(true);
    expect(canRefund('COMPLETED')).toBe(true);
    expect(canRefund('PENDING_PAYMENT')).toBe(false);
    expect(canRefund('REFUNDED')).toBe(false);
  });

  it('gives the kitchen exactly one forward action per stage', () => {
    expect(kitchenActions('PAID').map((a) => a.to)).toEqual(['ACCEPTED', 'CANCELLED']);
    expect(kitchenActions('ACCEPTED').map((a) => a.to)).toEqual(['PREPARING', 'CANCELLED']);
    expect(kitchenActions('PREPARING').map((a) => a.to)).toEqual(['READY']);
    expect(kitchenActions('READY').map((a) => a.to)).toEqual(['COMPLETED']);
    expect(kitchenActions('COMPLETED')).toEqual([]);
  });

  it('does not allow cancelling once preparation has started', () => {
    expect(kitchenActions('PREPARING').some((a) => a.to === 'CANCELLED')).toBe(false);
  });
});
