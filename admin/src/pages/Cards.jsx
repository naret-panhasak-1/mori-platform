import { useEffect, useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Button, Dialog, DialogActions, DialogContent, DialogTitle, MenuItem, Stack, TextField, Typography } from '@mui/material';
import { z } from 'zod';
import { get, post } from '../api/client.js';
import PageHeader from '../components/PageHeader.jsx';
import DataTable from '../components/DataTable.jsx';
import StatusChip from '../components/StatusChip.jsx';
import FormDialog from '../components/FormDialog.jsx';
import useApiMutation from '../components/useApiMutation.js';
import useZodForm from '../components/useZodForm.js';
import { SelectInput, TextInput } from '../components/fields.jsx';
import { dateTime, humanize, money } from '../utils/format.js';

const issueSchema = z.object({
  cardNumber: z.string().regex(/^[0-9]{12,19}$/, 'Digits only, 12 to 19 long'),
  pin: z.string().regex(/^\d{4,6}$/, '4 to 6 digits'),
  initialBalance: z.coerce.number({ invalid_type_error: 'Enter an amount' }).min(0, 'Cannot be negative'),
});

function IssueDialog({ open, onClose }) {
  const form = useZodForm(issueSchema, { cardNumber: '', pin: '', initialBalance: 0 });
  useEffect(() => {
    if (open) form.reset({ cardNumber: '', pin: '', initialBalance: 0 });
  }, [open, form]);
  const save = useApiMutation((v) => post('/admin/cards', v), { invalidate: [['cards']], success: 'Card issued', onSuccess: onClose });
  return (
    <FormDialog open={open} title="Issue membership card" onClose={onClose} submitting={save.isPending} submitLabel="Issue card" onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <Typography variant="body2" color="text.secondary">
        The customer links the card in the app with the number and PIN. The number is stored only as a hash plus its last 4 digits, so write it down now.
      </Typography>
      <TextInput control={form.control} name="cardNumber" label="Card number" autoComplete="off" />
      <TextInput control={form.control} name="pin" label="PIN" type="password" autoComplete="new-password" />
      <TextInput control={form.control} name="initialBalance" label="Opening balance (USD)" type="number" slotProps={{ htmlInput: { step: '0.01', min: 0 } }} />
    </FormDialog>
  );
}

const adjustSchema = z.object({
  type: z.enum(['TOPUP', 'ADJUSTMENT']),
  amount: z.coerce.number({ invalid_type_error: 'Enter an amount' }).refine((v) => v !== 0, 'Cannot be zero'),
  note: z.string().max(255),
});

function AdjustDialog({ card, onClose }) {
  const form = useZodForm(adjustSchema, { type: 'TOPUP', amount: 0, note: '' });
  useEffect(() => {
    if (card) form.reset({ type: 'TOPUP', amount: 0, note: '' });
  }, [card, form]);
  const type = form.watch('type');
  const save = useApiMutation((v) => post(`/admin/cards/${card.id}/adjust`, { ...v, note: v.note || null }), {
    invalidate: [['cards'], ['card-transactions']],
    success: 'Balance updated',
    onSuccess: onClose,
  });
  const submit = form.handleSubmit((v) => {
    if (v.type === 'TOPUP' && v.amount < 0) {
      form.setError('amount', { message: 'A top-up must be positive' });
      return;
    }
    save.mutate(v);
  });
  return (
    <FormDialog open={Boolean(card)} title={card ? `Card •••• ${card.last4}: balance ${money(card.balance)}` : ''} onClose={onClose} submitting={save.isPending} onSubmit={submit}>
      <SelectInput control={form.control} name="type" label="Type" options={[{ value: 'TOPUP', label: 'Top-up (add funds)' }, { value: 'ADJUSTMENT', label: 'Correction (+/−)' }]} />
      <TextInput control={form.control} name="amount" label={type === 'TOPUP' ? 'Amount to add (USD)' : 'Amount (+/− USD)'} type="number" slotProps={{ htmlInput: { step: '0.01' } }} />
      <TextInput control={form.control} name="note" label="Note" />
    </FormDialog>
  );
}

function TransactionsDialog({ card, onClose }) {
  const { data } = useQuery({ queryKey: ['card-transactions', card?.id], queryFn: () => get(`/admin/cards/${card.id}/transactions`, { size: 50 }), enabled: Boolean(card) });
  return (
    <Dialog open={Boolean(card)} onClose={onClose} fullWidth maxWidth="md">
      <DialogTitle>{card ? `Card •••• ${card.last4}: transactions` : ''}</DialogTitle>
      <DialogContent dividers>
        <DataTable
          rows={data ?? []}
          empty="No transactions"
          columns={[
            { key: 'createdAt', label: 'When', render: (t) => dateTime(t.createdAt) },
            { key: 'type', label: 'Type', render: (t) => humanize(t.type) },
            { key: 'amount', label: 'Amount', align: 'right', render: (t) => money(t.amount) },
            { key: 'balanceAfter', label: 'Balance after', align: 'right', render: (t) => money(t.balanceAfter) },
            { key: 'note', label: 'Note' },
          ]}
        />
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Close</Button>
      </DialogActions>
    </Dialog>
  );
}

export default function Cards() {
  const [filters, setFilters] = useState({ last4: '', status: '', linked: '' });
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [issuing, setIssuing] = useState(false);
  const [adjusting, setAdjusting] = useState(null);
  const [viewing, setViewing] = useState(null);
  const params = { last4: filters.last4, status: filters.status, linked: filters.linked, page, size };
  const { data, isFetching } = useQuery({ queryKey: ['cards', params], queryFn: () => get('/admin/cards', params), placeholderData: keepPreviousData });
  const setStatus = useApiMutation(({ id, status }) => post(`/admin/cards/${id}/status`, { status }), { invalidate: [['cards']], success: 'Card status updated' });
  const set = (key) => (e) => {
    setFilters((f) => ({ ...f, [key]: e.target.value }));
    setPage(0);
  };

  return (
    <>
      <PageHeader title="Membership cards" subtitle="Issue cards, top up balances and control card status" actions={<Button variant="contained" onClick={() => setIssuing(true)}>Issue card</Button>} />
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ mb: 2 }}>
        <TextField size="small" label="Last 4 digits" value={filters.last4} onChange={set('last4')} slotProps={{ htmlInput: { maxLength: 4 } }} />
        <TextField select size="small" label="Status" value={filters.status} onChange={set('status')} sx={{ minWidth: 150 }}>
          <MenuItem value="">All</MenuItem>
          {['ACTIVE', 'INACTIVE', 'BLOCKED'].map((s) => (
            <MenuItem key={s} value={s}>{humanize(s)}</MenuItem>
          ))}
        </TextField>
        <TextField select size="small" label="Linked" value={filters.linked} onChange={set('linked')} sx={{ minWidth: 150 }}>
          <MenuItem value="">All</MenuItem>
          <MenuItem value="true">Linked</MenuItem>
          <MenuItem value="false">Not linked</MenuItem>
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
        columns={[
          { key: 'last4', label: 'Card', render: (c) => `•••• ${c.last4}` },
          { key: 'balance', label: 'Balance', align: 'right', render: (c) => money(c.balance) },
          { key: 'userId', label: 'Linked', render: (c) => (c.userId ? dateTime(c.linkedAt) : 'Not linked') },
          {
            key: 'status',
            label: 'Status',
            render: (c) => (
              <TextField select size="small" value={c.status} onChange={(e) => setStatus.mutate({ id: c.id, status: e.target.value })} variant="standard">
                {['ACTIVE', 'INACTIVE', 'BLOCKED'].map((s) => (
                  <MenuItem key={s} value={s}><StatusChip status={s} /></MenuItem>
                ))}
              </TextField>
            ),
          },
          {
            key: 'actions',
            label: '',
            align: 'right',
            render: (c) => (
              <Stack direction="row" spacing={1} justifyContent="flex-end">
                <Button size="small" onClick={() => setViewing(c)}>History</Button>
                <Button size="small" onClick={() => setAdjusting(c)}>Top up / correct</Button>
              </Stack>
            ),
          },
        ]}
      />
      <IssueDialog open={issuing} onClose={() => setIssuing(false)} />
      <AdjustDialog card={adjusting} onClose={() => setAdjusting(null)} />
      <TransactionsDialog card={viewing} onClose={() => setViewing(null)} />
    </>
  );
}
