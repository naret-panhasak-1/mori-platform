import { Chip } from '@mui/material';
import { humanize } from '../utils/format.js';

const COLORS = {
  PENDING_PAYMENT: 'warning',
  PAID: 'info',
  ACCEPTED: 'info',
  PREPARING: 'secondary',
  READY: 'success',
  COMPLETED: 'success',
  CANCELLED: 'default',
  REFUNDED: 'default',
  SUCCESS: 'success',
  PENDING: 'warning',
  FAILED: 'error',
  REFUND_REQUIRED: 'error',
  ACTIVE: 'success',
  INACTIVE: 'default',
  LOCKED: 'error',
  BLOCKED: 'error',
  DELETED: 'default',
  CLOSED_TEMPORARILY: 'warning',
  SCHEDULED: 'info',
  SENT: 'success',
};

export default function StatusChip({ status, size = 'small' }) {
  return <Chip size={size} label={humanize(status)} color={COLORS[status] ?? 'default'} variant={COLORS[status] ? 'filled' : 'outlined'} />;
}
