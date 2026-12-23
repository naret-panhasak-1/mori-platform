import { useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, MenuItem, Stack, TextField, Typography } from '@mui/material';
import { z } from 'zod';
import { get, post } from '../api/client.js';
import PageHeader from '../components/PageHeader.jsx';
import DataTable from '../components/DataTable.jsx';
import StatusChip from '../components/StatusChip.jsx';
import FormDialog from '../components/FormDialog.jsx';
import ReasonDialog from '../components/ReasonDialog.jsx';
import useApiMutation from '../components/useApiMutation.js';
import useZodForm from '../components/useZodForm.js';
import { SelectInput, TextInput } from '../components/fields.jsx';
import useDebounced from '../utils/useDebounced.js';
import { dateTime, humanize, money } from '../utils/format.js';

const adjustSchema = z.object({
  balanceType: z.enum(['POINTS', 'BUBBLES']),
  amount: z.coerce.number({ invalid_type_error: 'Enter an amount' }).int('Whole number').refine((v) => v !== 0, 'Cannot be zero'),
  reason: z.string().trim().min(5, 'At least 5 characters').max(255),
});

function AdjustDialog({ customerId, open, onClose }) {
  const form = useZodForm(adjustSchema, { balanceType: 'POINTS', amount: 0, reason: '' });
  const save = useApiMutation((v) => post(`/admin/customers/${customerId}/loyalty-adjustments`, v), {
    invalidate: [['customer', customerId]],
    success: 'Balance adjusted',
    onSuccess: () => {
      form.reset({ balanceType: 'POINTS', amount: 0, reason: '' });
      onClose();
    },
  });
  return (
    <FormDialog open={open} title="Adjust loyalty balance" onClose={onClose} submitting={save.isPending} submitLabel="Apply" onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <Typography variant="body2" color="text.secondary">Use a negative number to deduct. Every adjustment is ledgered, audited and shown to the customer.</Typography>
      <SelectInput control={form.control} name="balanceType" label="Balance" options={[{ value: 'POINTS', label: 'Points' }, { value: 'BUBBLES', label: 'Reward Bubbles' }]} />
      <TextInput control={form.control} name="amount" label="Amount (+/−)" type="number" />
      <TextInput control={form.control} name="reason" label="Reason" />
    </FormDialog>
  );
}

function CustomerDetail({ customerId, onClose }) {
  const [adjusting, setAdjusting] = useState(false);
  const [statusChange, setStatusChange] = useState(null);
  const { data } = useQuery({ queryKey: ['customer', customerId], queryFn: () => get(`/admin/customers/${customerId}`), enabled: Boolean(customerId) });
  const setStatus = useApiMutation(({ status, reason }) => post(`/admin/customers/${customerId}/status`, { status, reason }), {
    invalidate: [['customer', customerId], ['customers']],
    success: 'Account updated',
    onSuccess: () => setStatusChange(null),
  });
  const locked = data?.status === 'LOCKED';
  return (
    <Dialog open={Boolean(customerId)} onClose={onClose} fullWidth maxWidth="md">
      <DialogTitle>
        <Stack direction="row" spacing={1.5} alignItems="center">
          <span>{data?.fullName ?? data?.phone ?? 'Customer'}</span>
          {data && <StatusChip status={data.status} />}
        </Stack>
      </DialogTitle>
      <DialogContent dividers>
        {!data && <Typography color="text.secondary">Loading…</Typography>}
        {data && (
          <Stack spacing={3}>
            <Box sx={{ display: 'grid', gap: 1, gridTemplateColumns: { xs: '1fr', sm: '1fr 1fr' } }}>
              <Typography variant="body2">Phone: {data.phone ?? '—'}</Typography>
              <Typography variant="body2">Email: {data.email ?? '—'}</Typography>
              <Typography variant="body2">Language: {data.preferredLanguage}</Typography>
              <Typography variant="body2">Joined: {dateTime(data.createdAt)}</Typography>
              <Typography variant="body2">Last login: {dateTime(data.lastLoginAt) || '—'}</Typography>
            </Box>
            <Stack direction="row" spacing={4}>
              <Box>
                <Typography variant="h5" fontWeight={700}>{data.loyalty.points}</Typography>
                <Typography variant="caption" color="text.secondary">Points</Typography>
              </Box>
              <Box>
                <Typography variant="h5" fontWeight={700}>{data.loyalty.bubbles}</Typography>
                <Typography variant="caption" color="text.secondary">Reward Bubbles</Typography>
              </Box>
            </Stack>
            <Box>
              <Typography variant="subtitle2" sx={{ mb: 1 }}>Membership cards</Typography>
              <DataTable
                rows={data.cards}
                empty="No linked cards"
                columns={[
                  { key: 'last4', label: 'Card', render: (c) => `•••• ${c.last4}${c.defaultCard ? ' (default)' : ''}` },
                  { key: 'status', label: 'Status', render: (c) => <StatusChip status={c.status} /> },
                  { key: 'balance', label: 'Balance', align: 'right', render: (c) => money(c.balance) },
                ]}
              />
            </Box>
            <Box>
              <Typography variant="subtitle2" sx={{ mb: 1 }}>Recent orders</Typography>
              <DataTable
                rows={data.recentOrders}
                empty="No orders yet"
                columns={[
                  { key: 'orderNumber', label: 'Order' },
                  { key: 'createdAt', label: 'Created', render: (o) => dateTime(o.createdAt) },
                  { key: 'status', label: 'Status', render: (o) => <StatusChip status={o.status} /> },
                  { key: 'total', label: 'Total', align: 'right', render: (o) => money(o.total, o.currency) },
                ]}
              />
            </Box>
          </Stack>
        )}
      </DialogContent>
      <DialogActions>
        {data && data.status !== 'DELETED' && (
          <>
            <Button onClick={() => setAdjusting(true)} disabled={data.status !== 'ACTIVE'}>Adjust balance</Button>
            <Button color={locked ? 'primary' : 'error'} onClick={() => setStatusChange(locked ? 'ACTIVE' : 'LOCKED')}>
              {locked ? 'Unlock account' : 'Lock account'}
            </Button>
          </>
        )}
        <Box sx={{ flexGrow: 1 }} />
        <Button onClick={onClose}>Close</Button>
      </DialogActions>
      <AdjustDialog customerId={customerId} open={adjusting} onClose={() => setAdjusting(false)} />
      <ReasonDialog
        open={Boolean(statusChange)}
        title={statusChange === 'LOCKED' ? 'Lock account' : 'Unlock account'}
        message={statusChange === 'LOCKED' ? 'The customer is signed out of every device immediately and cannot log in until unlocked.' : 'The customer will be able to log in again.'}
        confirmLabel={statusChange === 'LOCKED' ? 'Lock' : 'Unlock'}
        danger={statusChange === 'LOCKED'}
        busy={setStatus.isPending}
        onClose={() => setStatusChange(null)}
        onConfirm={(reason) => setStatus.mutate({ status: statusChange, reason })}
      />
    </Dialog>
  );
}

export default function Customers() {
  const [q, setQ] = useState('');
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [selected, setSelected] = useState(null);
  const term = useDebounced(q);
  const params = { q: term, status, page, size };
  const { data, isFetching } = useQuery({ queryKey: ['customers', params], queryFn: () => get('/admin/customers', params), placeholderData: keepPreviousData });
  return (
    <>
      <PageHeader title="Customers" subtitle="Search accounts, review activity and manage access" />
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ mb: 2 }}>
        <TextField size="small" label="Name, phone or email" value={q} onChange={(e) => { setQ(e.target.value); setPage(0); }} sx={{ minWidth: 260 }} />
        <TextField select size="small" label="Status" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }} sx={{ minWidth: 150 }}>
          <MenuItem value="">All</MenuItem>
          {['ACTIVE', 'LOCKED', 'DELETED'].map((s) => (
            <MenuItem key={s} value={s}>{humanize(s)}</MenuItem>
          ))}
        </TextField>
      </Stack>
      <DataTable
        loading={isFetching}
        rows={data?.items ?? []}
        page={page}
        size={size}
        total={data?.total}
        onPage={setPage}
        onSize={(n) => { setSize(n); setPage(0); }}
        onRowClick={(row) => setSelected(row.id)}
        columns={[
          { key: 'fullName', label: 'Name', render: (c) => c.fullName ?? '—' },
          { key: 'phone', label: 'Phone' },
          { key: 'email', label: 'Email' },
          { key: 'status', label: 'Status', render: (c) => <StatusChip status={c.status} /> },
          { key: 'createdAt', label: 'Joined', render: (c) => dateTime(c.createdAt) },
        ]}
      />
      <CustomerDetail customerId={selected} onClose={() => setSelected(null)} />
    </>
  );
}
