export const PERMISSIONS = [
  'VIEW_ORDERS',
  'UPDATE_ORDER',
  'MANAGE_PRODUCTS',
  'MANAGE_OUTLETS',
  'MANAGE_PROMOTIONS',
  'MANAGE_CUSTOMERS',
  'MANAGE_LOYALTY',
  'MANAGE_PAYMENTS',
  'SEND_NOTIFICATIONS',
  'VIEW_REPORTS',
  'MANAGE_ADMINS',
];

/** Mirrors the backend's role defaults. Used only when the access token carries no permission list. */
export function defaultPermissions(role) {
  switch (role) {
    case 'SUPER_ADMIN':
      return [...PERMISSIONS];
    case 'ADMIN':
      return PERMISSIONS.filter((p) => p !== 'MANAGE_ADMINS');
    case 'OUTLET_MANAGER':
    case 'OUTLET_STAFF':
      return ['VIEW_ORDERS', 'UPDATE_ORDER'];
    default:
      return [];
  }
}
