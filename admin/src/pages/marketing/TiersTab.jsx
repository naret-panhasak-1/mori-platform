import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Button, Stack, Typography } from '@mui/material';
import { z } from 'zod';
import { get, post, put } from '../../api/client.js';
import DataTable from '../../components/DataTable.jsx';
import StatusChip from '../../components/StatusChip.jsx';
import FormDialog from '../../components/FormDialog.jsx';
import useApiMutation from '../../components/useApiMutation.js';
import useZodForm from '../../components/useZodForm.js';
import { SwitchInput, TextInput } from '../../components/fields.jsx';
import { money } from '../../utils/format.js';

export const tierSchema = z.object({
  name: z.string().trim().min(1, 'Name is required').max(60),
  minSpend: z.coerce.number({ invalid_type_error: 'Enter an amount' }).min(0, 'Cannot be negative'),
  bonusPointsPercent: z.coerce.number({ invalid_type_error: 'Enter a percentage' }).int('Whole number').min(0).max(100, 'At most 100'),
  benefits: z.string().max(500),
  active: z.boolean(),
});

function TierDialog({ open, tier, onClose }) {
  const form = useZodForm(tierSchema, {});
  useEffect(() => {
    if (!open) return;
    form.reset(tier
      ? { name: tier.name, minSpend: tier.minSpend, bonusPointsPercent: tier.bonusPointsPercent, benefits: tier.benefits ?? '', active: tier.active }
      : { name: '', minSpend: 0, bonusPointsPercent: 0, benefits: '', active: true });
  }, [open, tier, form]);
  const save = useApiMutation(
    (v) => {
      const body = { ...v, benefits: v.benefits.trim() === '' ? null : v.benefits };
      return tier ? put(`/admin/loyalty/tiers/${tier.id}`, body) : post('/admin/loyalty/tiers', body);
    },
    { invalidate: [['tiers']], success: 'Tier saved', onSuccess: onClose },
  );
  return (
    <FormDialog open={open} title={tier ? 'Edit tier' : 'New tier'} onClose={onClose} submitting={save.isPending} onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <TextInput control={form.control} name="name" label="Name" />
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        <TextInput control={form.control} name="minSpend" label="Reached after spending" type="number" helper="Total of paid orders, refunds excluded" />
        <TextInput control={form.control} name="bonusPointsPercent" label="Bonus points (%)" type="number" helper="Extra points on each order" />
      </Stack>
      <TextInput control={form.control} name="benefits" label="Benefits shown to customers (optional)" multiline minRows={2} />
      <SwitchInput control={form.control} name="active" label="Active" />
    </FormDialog>
  );
}

export default function TiersTab() {
  const [editing, setEditing] = useState(null);
  const [open, setOpen] = useState(false);
  const { data, isFetching } = useQuery({ queryKey: ['tiers'], queryFn: () => get('/admin/loyalty/tiers') });
  const edit = (tier) => {
    setEditing(tier);
    setOpen(true);
  };
  return (
    <>
      <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ mb: 1 }}>
        <Typography variant="body2" color="text.secondary">A customer's tier follows their total spend and updates by itself, so a refund can lower it. Start the first tier at 0 so everyone has one.</Typography>
        <Button variant="contained" onClick={() => edit(null)}>New tier</Button>
      </Stack>
      <DataTable
        loading={isFetching}
        rows={data ?? []}
        columns={[
          { key: 'name', label: 'Tier', render: (t) => <Typography variant="body2" fontWeight={600}>{t.name}</Typography> },
          { key: 'minSpend', label: 'From spend', align: 'right', render: (t) => money(t.minSpend) },
          { key: 'bonusPointsPercent', label: 'Bonus points', align: 'right', render: (t) => `+${t.bonusPointsPercent}%` },
          { key: 'benefits', label: 'Benefits', render: (t) => t.benefits ?? '' },
          { key: 'active', label: 'Status', render: (t) => <StatusChip status={t.active ? 'ACTIVE' : 'INACTIVE'} /> },
          { key: 'actions', label: '', align: 'right', render: (t) => <Button size="small" onClick={() => edit(t)}>Edit</Button> },
        ]}
      />
      <TierDialog open={open} tier={editing} onClose={() => setOpen(false)} />
    </>
  );
}
