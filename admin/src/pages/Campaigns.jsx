import { useEffect, useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Button, Stack, Typography } from '@mui/material';
import { z } from 'zod';
import { get, post } from '../api/client.js';
import PageHeader from '../components/PageHeader.jsx';
import DataTable from '../components/DataTable.jsx';
import StatusChip from '../components/StatusChip.jsx';
import FormDialog from '../components/FormDialog.jsx';
import ConfirmDialog from '../components/ConfirmDialog.jsx';
import useApiMutation from '../components/useApiMutation.js';
import useZodForm from '../components/useZodForm.js';
import { SelectInput, TextInput } from '../components/fields.jsx';
import { dateTime, humanize, toIsoOrNull } from '../utils/format.js';

const CATEGORIES = ['PROMOTION', 'SYSTEM', 'LOYALTY', 'MEMBERSHIP'];
const schema = z
  .object({
    title: z.string().trim().min(1, 'Title is required').max(150),
    body: z.string().trim().min(1, 'Message is required').max(1000),
    category: z.enum(['ORDER', 'PAYMENT', 'LOYALTY', 'PROMOTION', 'MEMBERSHIP', 'SYSTEM']),
    deepLink: z.string().max(255),
    audience: z.enum(['ALL', 'MEMBERS', 'SEGMENT']),
    segmentId: z.string(),
    scheduledAt: z.string(),
  })
  .superRefine((v, ctx) => {
    if (v.audience === 'SEGMENT' && !v.segmentId) {
      ctx.addIssue({ code: 'custom', path: ['segmentId'], message: 'Choose a segment' });
    }
  });

function CampaignDialog({ open, onClose }) {
  const form = useZodForm(schema, {});
  const segments = useQuery({ queryKey: ['segments'], queryFn: () => get('/admin/segments'), enabled: open });
  useEffect(() => {
    if (open) form.reset({ title: '', body: '', category: 'PROMOTION', deepLink: '', audience: 'ALL', segmentId: '', scheduledAt: '' });
  }, [open, form]);
  const scheduledAt = form.watch('scheduledAt');
  const audience = form.watch('audience');
  const save = useApiMutation((v) => post('/admin/campaigns', { ...v, segmentId: v.audience === 'SEGMENT' ? v.segmentId : null, deepLink: v.deepLink || null, scheduledAt: toIsoOrNull(v.scheduledAt) }), {
    invalidate: [['campaigns']],
    success: 'Campaign saved',
    onSuccess: onClose,
  });
  return (
    <FormDialog open={open} title="New campaign" onClose={onClose} submitting={save.isPending} submitLabel={scheduledAt ? 'Schedule' : 'Send now'} onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <Typography variant="body2" color="text.secondary">Sent to the in-app inbox and as a push notification. Leave the time empty to send immediately.</Typography>
      <TextInput control={form.control} name="title" label="Title" />
      <TextInput control={form.control} name="body" label="Message" multiline minRows={3} />
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        <SelectInput control={form.control} name="audience" label="Audience" options={[{ value: 'ALL', label: 'All customers' }, { value: 'MEMBERS', label: 'Members with an active card' }, { value: 'SEGMENT', label: 'A customer segment' }]} />
        <SelectInput control={form.control} name="category" label="Category" options={CATEGORIES.map((c) => ({ value: c, label: humanize(c) }))} />
      </Stack>
      {audience === 'SEGMENT' && (
        <SelectInput control={form.control} name="segmentId" label="Segment" allowEmpty options={(segments.data ?? []).filter((s) => s.active).map((s) => ({ value: s.id, label: `${s.name} (${s.customerCount})` }))} />
      )}
      <TextInput control={form.control} name="deepLink" label="Opens (optional, e.g. mori://rewards)" />
      <TextInput control={form.control} name="scheduledAt" label="Send at (optional)" type="datetime-local" />
    </FormDialog>
  );
}

export default function Campaigns() {
  const segmentList = useQuery({ queryKey: ['segments'], queryFn: () => get('/admin/segments') });
  const audienceLabel = (c) => {
    if (c.audience === 'MEMBERS') return 'Members';
    if (c.audience === 'SEGMENT') return `Segment: ${segmentList.data?.find((s) => s.id === c.segmentId)?.name ?? 'removed'}`;
    return 'Everyone';
  };
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [creating, setCreating] = useState(false);
  const [cancelling, setCancelling] = useState(null);
  const { data, isFetching } = useQuery({ queryKey: ['campaigns', page, size], queryFn: () => get('/admin/campaigns', { page, size }), placeholderData: keepPreviousData, refetchInterval: 30000 });
  const cancel = useApiMutation((id) => post(`/admin/campaigns/${id}/cancel`), { invalidate: [['campaigns']], success: 'Campaign cancelled', onSuccess: () => setCancelling(null) });
  return (
    <>
      <PageHeader title="Campaigns" subtitle="Broadcast messages to customers" actions={<Button variant="contained" onClick={() => setCreating(true)}>New campaign</Button>} />
      <DataTable
        loading={isFetching}
        rows={data?.items ?? []}
        page={page}
        size={size}
        total={data?.total}
        onPage={setPage}
        onSize={(n) => { setSize(n); setPage(0); }}
        columns={[
          { key: 'title', label: 'Campaign', render: (c) => <><Typography variant="body2" fontWeight={600}>{c.title}</Typography><Typography variant="caption" color="text.secondary">{c.body}</Typography></> },
          { key: 'audience', label: 'Audience', render: audienceLabel },
          { key: 'scheduledAt', label: 'Scheduled', render: (c) => dateTime(c.scheduledAt) },
          { key: 'status', label: 'Status', render: (c) => <StatusChip status={c.status} /> },
          { key: 'recipientCount', label: 'Recipients', align: 'right', render: (c) => c.recipientCount ?? '—' },
          { key: 'actions', label: '', align: 'right', render: (c) => (c.status === 'SCHEDULED' ? <Button size="small" color="error" onClick={() => setCancelling(c)}>Cancel</Button> : null) },
        ]}
      />
      <CampaignDialog open={creating} onClose={() => setCreating(false)} />
      <ConfirmDialog open={Boolean(cancelling)} title="Cancel campaign" message={`Cancel "${cancelling?.title ?? ''}"? It will not be sent.`} confirmLabel="Cancel campaign" danger busy={cancel.isPending} onClose={() => setCancelling(null)} onConfirm={() => cancel.mutate(cancelling.id)} />
    </>
  );
}
