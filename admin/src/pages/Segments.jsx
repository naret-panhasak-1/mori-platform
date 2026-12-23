import { useEffect, useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Alert, Button, Dialog, DialogActions, DialogContent, DialogTitle, Stack, Typography } from '@mui/material';
import { z } from 'zod';
import { get, post, put } from '../api/client.js';
import PageHeader from '../components/PageHeader.jsx';
import DataTable from '../components/DataTable.jsx';
import StatusChip from '../components/StatusChip.jsx';
import FormDialog from '../components/FormDialog.jsx';
import useApiMutation from '../components/useApiMutation.js';
import useZodForm from '../components/useZodForm.js';
import { MultiSelectInput, SelectInput, SwitchInput, TextInput } from '../components/fields.jsx';
import { dateTime, errorMessage, money } from '../utils/format.js';
import { describeRules, fromRules, rulesProblem, toRules } from '../utils/segments.js';

const optional = (schema) => z.preprocess((v) => (v === '' || v === null || v === undefined ? '' : v), z.union([z.literal(''), schema]));
const count = optional(z.coerce.number({ invalid_type_error: 'Enter a number' }).int('Whole number').min(0, 'Cannot be negative'));
const amount = optional(z.coerce.number({ invalid_type_error: 'Enter an amount' }).min(0, 'Cannot be negative'));
const days = optional(z.coerce.number({ invalid_type_error: 'Enter a number' }).int('Whole number').min(1, 'At least 1').max(3650, 'At most 3650'));

export const segmentSchema = z.object({
  name: z.string().trim().min(1, 'Name is required').max(100),
  description: z.string().max(500),
  active: z.boolean(),
  minOrders: count,
  maxOrders: count,
  minSpend: amount,
  maxSpend: amount,
  orderedWithinDays: days,
  inactiveDays: days,
  joinedWithinDays: days,
  card: z.enum(['ANY', 'YES', 'NO']),
  tierIds: z.array(z.string()),
  outletId: z.string(),
});

function SegmentDialog({ open, segment, onClose }) {
  const tiers = useQuery({ queryKey: ['tiers'], queryFn: () => get('/admin/loyalty/tiers'), enabled: open });
  const outlets = useQuery({ queryKey: ['outlets'], queryFn: () => get('/admin/outlets'), enabled: open });
  const form = useZodForm(segmentSchema, {});
  const [formError, setFormError] = useState('');
  const [preview, setPreview] = useState(null);
  useEffect(() => {
    if (!open) return;
    setFormError('');
    setPreview(null);
    form.reset(segment ? { name: segment.name, description: segment.description ?? '', active: segment.active, ...fromRules(segment.rules) } : { name: '', description: '', active: true, ...fromRules({}) });
  }, [open, segment, form]);

  const save = useApiMutation(
    (v) => {
      const body = { name: v.name, description: v.description.trim() === '' ? null : v.description, active: v.active, rules: toRules(v) };
      return segment ? put(`/admin/segments/${segment.id}`, body) : post('/admin/segments', body);
    },
    { invalidate: [['segments']], success: 'Segment saved', onSuccess: onClose },
  );
  const countMatches = useApiMutation((rules) => post('/admin/segments/preview', { rules }), { onSuccess: (data) => setPreview(data.count) });

  const submit = form.handleSubmit((v) => {
    const problem = rulesProblem(toRules(v));
    setFormError(problem ?? '');
    if (!problem) save.mutate(v);
  });
  const previewNow = async () => {
    if (!(await form.trigger())) return;
    const rules = toRules(form.getValues());
    const problem = rulesProblem(rules);
    setFormError(problem ?? '');
    if (!problem) countMatches.mutate(rules);
  };

  return (
    <FormDialog open={open} title={segment ? 'Edit segment' : 'New segment'} onClose={onClose} submitting={save.isPending} onSubmit={submit} error={formError} maxWidth="md">
      <TextInput control={form.control} name="name" label="Name" />
      <TextInput control={form.control} name="description" label="Description (optional)" />
      <Typography variant="subtitle2">Customers who match all of these conditions</Typography>
      <Typography variant="caption" color="text.secondary" sx={{ mt: '-8px !important' }}>
        Orders and spend count paid orders that were not cancelled or refunded. Leave a field empty to ignore it.
      </Typography>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        <TextInput control={form.control} name="minOrders" label="At least this many orders" type="number" />
        <TextInput control={form.control} name="maxOrders" label="At most this many orders" type="number" helper="0 = never ordered" />
      </Stack>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        <TextInput control={form.control} name="minSpend" label="Spent at least" type="number" />
        <TextInput control={form.control} name="maxSpend" label="Spent at most" type="number" />
      </Stack>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        <TextInput control={form.control} name="orderedWithinDays" label="Ordered in the last (days)" type="number" />
        <TextInput control={form.control} name="inactiveDays" label="No order for (days)" type="number" />
        <TextInput control={form.control} name="joinedWithinDays" label="Joined in the last (days)" type="number" />
      </Stack>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        <SelectInput control={form.control} name="card" label="Membership card" options={[{ value: 'ANY', label: 'Any' }, { value: 'YES', label: 'Has an active card' }, { value: 'NO', label: 'Has no card' }]} />
        <SelectInput control={form.control} name="outletId" label="Has ordered at" allowEmpty options={(outlets.data ?? []).map((o) => ({ value: o.id, label: o.name }))} />
      </Stack>
      <MultiSelectInput control={form.control} name="tierIds" label="Membership tier (any of)" options={(tiers.data ?? []).filter((t) => t.active).map((t) => ({ value: t.id, label: t.name }))} />
      <SwitchInput control={form.control} name="active" label="Active (can be used for campaigns)" />
      <Stack direction="row" spacing={2} alignItems="center">
        <Button variant="outlined" onClick={previewNow} disabled={countMatches.isPending}>Count matching customers</Button>
        {preview !== null && <Typography variant="body2" fontWeight={600}>{preview} customer{preview === 1 ? '' : 's'} match right now</Typography>}
      </Stack>
    </FormDialog>
  );
}

function MembersDialog({ segment, onClose }) {
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  useEffect(() => setPage(0), [segment?.id]);
  const { data, isFetching, error } = useQuery({ queryKey: ['segment-members', segment?.id, page, size], queryFn: () => get(`/admin/segments/${segment.id}/customers`, { page, size }), enabled: Boolean(segment), placeholderData: keepPreviousData });
  return (
    <Dialog open={Boolean(segment)} onClose={onClose} fullWidth maxWidth="md">
      <DialogTitle>{segment?.name} · customers</DialogTitle>
      <DialogContent dividers>
        {error && <Alert severity="error" sx={{ mb: 2 }}>{errorMessage(error)}</Alert>}
        <DataTable
          loading={isFetching}
          rows={data?.items ?? []}
          page={page}
          size={size}
          total={data?.total}
          onPage={setPage}
          onSize={(n) => { setSize(n); setPage(0); }}
          empty="No customers match right now"
          columns={[
            { key: 'fullName', label: 'Customer', render: (c) => <>{c.fullName}<Typography variant="caption" color="text.secondary" display="block">{c.phone}</Typography></> },
            { key: 'tier', label: 'Tier', render: (c) => c.tier ?? '' },
            { key: 'orders', label: 'Orders', align: 'right' },
            { key: 'spend', label: 'Spent', align: 'right', render: (c) => money(c.spend) },
            { key: 'lastOrderAt', label: 'Last order', render: (c) => dateTime(c.lastOrderAt) },
          ]}
        />
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Close</Button>
      </DialogActions>
    </Dialog>
  );
}

export default function Segments() {
  const [editing, setEditing] = useState(null);
  const [open, setOpen] = useState(false);
  const [viewing, setViewing] = useState(null);
  const { data, isFetching } = useQuery({ queryKey: ['segments'], queryFn: () => get('/admin/segments') });
  const tiers = useQuery({ queryKey: ['tiers'], queryFn: () => get('/admin/loyalty/tiers') });
  const outlets = useQuery({ queryKey: ['outlets'], queryFn: () => get('/admin/outlets') });
  const edit = (segment) => {
    setEditing(segment);
    setOpen(true);
  };
  return (
    <>
      <PageHeader title="Segments" subtitle="Groups of customers defined by rules. Pick one as the audience of a campaign." actions={<Button variant="contained" onClick={() => edit(null)}>New segment</Button>} />
      <DataTable
        loading={isFetching}
        rows={data ?? []}
        empty="No segments yet"
        columns={[
          { key: 'name', label: 'Segment', render: (s) => <><Typography variant="body2" fontWeight={600}>{s.name}</Typography>{s.description && <Typography variant="caption" color="text.secondary" display="block">{s.description}</Typography>}</> },
          { key: 'rules', label: 'Rules', render: (s) => <Typography variant="body2">{describeRules(s.rules, { tiers: tiers.data ?? [], outlets: outlets.data ?? [] })}</Typography> },
          { key: 'customerCount', label: 'Customers', align: 'right' },
          { key: 'active', label: 'Status', render: (s) => <StatusChip status={s.active ? 'ACTIVE' : 'INACTIVE'} /> },
          { key: 'actions', label: '', align: 'right', render: (s) => <><Button size="small" onClick={() => setViewing(s)}>Customers</Button><Button size="small" onClick={() => edit(s)}>Edit</Button></> },
        ]}
      />
      <SegmentDialog open={open} segment={editing} onClose={() => setOpen(false)} />
      <MembersDialog segment={viewing} onClose={() => setViewing(null)} />
    </>
  );
}
