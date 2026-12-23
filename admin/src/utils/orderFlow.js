// Mirrors the backend order state machine so the UI only offers moves the API will accept.
const NEXT = {
  PENDING_PAYMENT: ['PAID', 'CANCELLED'],
  PAID: ['ACCEPTED', 'CANCELLED', 'REFUNDED'],
  ACCEPTED: ['PREPARING', 'CANCELLED', 'REFUNDED'],
  PREPARING: ['READY', 'REFUNDED'],
  READY: ['COMPLETED', 'REFUNDED'],
  COMPLETED: ['REFUNDED'],
  CANCELLED: [],
  REFUNDED: [],
};

/** Statuses an admin may set directly (PAID comes from payment, REFUNDED from the refund action). */
const ADMIN_SETTABLE = ['ACCEPTED', 'PREPARING', 'READY', 'COMPLETED', 'CANCELLED'];

export function adminNextStatuses(status) {
  return (NEXT[status] ?? []).filter((s) => ADMIN_SETTABLE.includes(s));
}

export function canRefund(status) {
  return (NEXT[status] ?? []).includes('REFUNDED');
}

export const ORDER_STATUSES = Object.keys(NEXT);

/** What kitchen staff can do with an order in a given status. */
export function kitchenActions(status) {
  switch (status) {
    case 'PAID':
      return [
        { to: 'ACCEPTED', label: 'Accept', primary: true },
        { to: 'CANCELLED', label: 'Reject', danger: true },
      ];
    case 'ACCEPTED':
      return [
        { to: 'PREPARING', label: 'Start preparing', primary: true },
        { to: 'CANCELLED', label: 'Cancel', danger: true },
      ];
    case 'PREPARING':
      return [{ to: 'READY', label: 'Mark ready', primary: true }];
    case 'READY':
      return [{ to: 'COMPLETED', label: 'Complete', primary: true }];
    default:
      return [];
  }
}

export const KITCHEN_COLUMNS = [
  { status: 'PAID', title: 'New' },
  { status: 'ACCEPTED', title: 'Accepted' },
  { status: 'PREPARING', title: 'Preparing' },
  { status: 'READY', title: 'Ready' },
];
