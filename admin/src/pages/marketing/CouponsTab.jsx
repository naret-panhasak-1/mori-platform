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
import { MultiSelectInput, SelectInput, SwitchInput, TextInput } from '../../components/fields.jsx';
import { dateTime, humanize, money, toIsoOrNull, toLocalInput } from '../../utils/format.js';

const TYPES = ['PERCENT_DISCOUNT', 'FIXED_DISCOUNT'];
const optionalInt = z.preprocess((v) => (v === '' || v === null || v === undefined ? null : Number(v)), z.number().int('Whole number').min(1, 'Must be at least 1').nullable());

export const couponSchema = z
  .object({
    code: z.string().trim().regex(/^[A-Za-z0-9_-]{3,40}$/, 'Use 3-40 letters, digits, dashes or underscores'),
    title: z.string().trim().min(1, 'Title is required').max(150),
    description: z.string().max(1000),
    type: z.enum(TYPES),
    value: z.coerce.number({ invalid_type_error: 'Enter a value' }).positive('Must be greater than 0'),
    minOrder: z.coerce.number({ invalid_type_error: 'Enter an amount' }).min(0),
    startsAt: z.string().min(1, 'Start is required'),
    endsAt: z.string().min(1, 'End is required'),
    usageLimit: optionalInt,
    perUserLimit: z.coerce.number({ invalid_type_error: 'Enter a number' }).int('Whole number').min(1, 'At least 1').max(100),
    memberOnly: z.boolean(),
    listed: z.boolean(),
    active: z.boolean(),
    productIds: z.array(z.string()),
    outletIds: z.array(z.string()),
  })
  .superRefine((v, ctx) => {
    if (v.startsAt && v.endsAt && new Date(v.endsAt) <= new Date(v.startsAt)) {
      ctx.addIssue({ code: 'custom', path: ['endsAt'], message: 'Must be after the start' });
    }
    if (v.type === 'PERCENT_DISCOUNT' && v.value > 100) {
      ctx.addIssue({ code: 'custom', path: ['value'], message: 'A percentage cannot be more than 100' });
    }
  });

export function discountLabel(coupon) {
  return coupon.type === 'PERCENT_DISCOUNT' ? `${Number(coupon.value)}% off` : `${money(coupon.value)} off`;
}

function CouponDialog({ open, coupon, onClose }) {
  const products = useQuery({ queryKey: ['products', 'all'], queryFn: () => get('/admin/catalog/products', { size: 100 }), enabled: open });
  const outlets = useQuery({ queryKey: ['outlets'], queryFn: () => get('/admin/outlets'), enabled: open });
  const form = useZodForm(couponSchema, {});
  useEffect(() => {
    if (!open) return;
    const now = new Date();
    const inThreeMonths = new Date(now.getTime() + 90 * 86400000);
    form.reset(
      coupon
        ? {
            code: coupon.code,
            title: coupon.title,
            description: coupon.description ?? '',
            type: coupon.type,
            value: coupon.value,
            minOrder: coupon.minOrder,
            startsAt: toLocalInput(coupon.startsAt),
            endsAt: toLocalInput(coupon.endsAt),
            usageLimit: coupon.usageLimit ?? '',
            perUserLimit: coupon.perUserLimit,
            memberOnly: coupon.memberOnly,
            listed: coupon.listed,
            active: coupon.active,
            productIds: coupon.productIds ?? [],
            outletIds: coupon.outletIds ?? [],
          }
        : {
            code: '',
            title: '',
            description: '',
            type: 'FIXED_DISCOUNT',
            value: 1,
            minOrder: 0,
            startsAt: toLocalInput(now.toISOString()),
            endsAt: toLocalInput(inThreeMonths.toISOString()),
            usageLimit: '',
            perUserLimit: 1,
            memberOnly: false,
            listed: true,
            active: true,
            productIds: [],
            outletIds: [],
          },
    );
  }, [open, coupon, form]);
  const type = form.watch('type');
  const save = useApiMutation(
    (v) => {
      const body = {
        ...v,
        code: v.code.trim().toUpperCase(),
        description: v.description.trim() === '' ? null : v.description,
        startsAt: toIsoOrNull(v.startsAt),
        endsAt: toIsoOrNull(v.endsAt),
      };
      return coupon ? put(`/admin/coupons/${coupon.id}`, body) : post('/admin/coupons', body);
    },
    { invalidate: [['coupons']], success: 'Coupon saved', onSuccess: onClose },
  );
  const locked = Boolean(coupon && coupon.claimCount > 0);
  return (
    <FormDialog open={open} title={coupon ? 'Edit coupon' : 'New coupon'} onClose={onClose} submitting={save.isPending} onSubmit={form.handleSubmit((v) => save.mutate(v))} maxWidth="md">
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        <TextInput control={form.control} name="code" label="Code" disabled={locked} helper={locked ? 'Customers have claimed this coupon, so the code is fixed' : 'What customers type to claim it'} />
        <TextInput control={form.control} name="title" label="Title" />
      </Stack>
      <TextInput control={form.control} name="description" label="Description (optional)" multiline minRows={2} />
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        <SelectInput control={form.control} name="type" label="Discount type" options={TYPES.map((t) => ({ value: t, label: humanize(t) }))} />
        <TextInput control={form.control} name="value" label={type === 'PERCENT_DISCOUNT' ? 'Percent off' : 'Amount off'} type="number" />
        <TextInput control={form.control} name="minOrder" label="Minimum order" type="number" />
      </Stack>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        <TextInput control={form.control} name="startsAt" label="Starts" type="datetime-local" />
        <TextInput control={form.control} name="endsAt" label="Ends" type="datetime-local" />
      </Stack>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        <TextInput control={form.control} name="usageLimit" label="Total claims (empty = unlimited)" type="number" />
        <TextInput control={form.control} name="perUserLimit" label="Claims per customer" type="number" />
      </Stack>
      <MultiSelectInput control={form.control} name="productIds" label="Only these products (empty = all)" options={(products.data?.items ?? []).map((p) => ({ value: p.id, label: p.name }))} />
      <MultiSelectInput control={form.control} name="outletIds" label="Only these outlets (empty = all)" options={(outlets.data ?? []).map((o) => ({ value: o.id, label: o.name }))} />
      <Stack direction="row" spacing={2} flexWrap="wrap">
        <SwitchInput control={form.control} name="memberOnly" label="Members with a card only" />
        <SwitchInput control={form.control} name="listed" label="Show in the app's coupon list" />
        <SwitchInput control={form.control} name="active" label="Active" />
      </Stack>
    </FormDialog>
  );
}

export default function CouponsTab() {
  const [editing, setEditing] = useState(null);
  const [open, setOpen] = useState(false);
  const { data, isFetching } = useQuery({ queryKey: ['coupons'], queryFn: () => get('/admin/coupons') });
  const edit = (coupon) => {
    setEditing(coupon);
    setOpen(true);
  };
  return (
    <>
      <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ mb: 1 }}>
        <Typography variant="body2" color="text.secondary">Customers claim a coupon with its code (or from the list in the app), then use it on one order.</Typography>
        <Button variant="contained" onClick={() => edit(null)}>New coupon</Button>
      </Stack>
      <DataTable
        loading={isFetching}
        rows={data ?? []}
        columns={[
          { key: 'code', label: 'Code', render: (c) => <Typography variant="body2" fontWeight={600}>{c.code}</Typography> },
          { key: 'title', label: 'Coupon', render: (c) => <><Typography variant="body2">{c.title}</Typography><Typography variant="caption" color="text.secondary">{discountLabel(c)}{c.minOrder > 0 ? ` · min ${money(c.minOrder)}` : ''}{c.memberOnly ? ' · members only' : ''}</Typography></> },
          { key: 'valid', label: 'Valid', render: (c) => `${dateTime(c.startsAt)} – ${dateTime(c.endsAt)}` },
          { key: 'claims', label: 'Claimed / used', align: 'right', render: (c) => `${c.claimCount}${c.usageLimit ? ` of ${c.usageLimit}` : ''} / ${c.usedCount}` },
          { key: 'active', label: 'Status', render: (c) => <StatusChip status={c.active ? 'ACTIVE' : 'INACTIVE'} /> },
          { key: 'actions', label: '', align: 'right', render: (c) => <Button size="small" onClick={() => edit(c)}>Edit</Button> },
        ]}
      />
      <CouponDialog open={open} coupon={editing} onClose={() => setOpen(false)} />
    </>
  );
}
