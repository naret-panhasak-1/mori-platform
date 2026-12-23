import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Alert, Box, Button, Stack, Tab, Tabs, Typography } from '@mui/material';
import { z } from 'zod';
import { del, get, post, put } from '../api/client.js';
import PageHeader from '../components/PageHeader.jsx';
import DataTable from '../components/DataTable.jsx';
import StatusChip from '../components/StatusChip.jsx';
import FormDialog from '../components/FormDialog.jsx';
import ConfirmDialog from '../components/ConfirmDialog.jsx';
import useApiMutation from '../components/useApiMutation.js';
import useZodForm from '../components/useZodForm.js';
import { MultiSelectInput, SelectInput, SwitchInput, TextInput } from '../components/fields.jsx';
import ImageInput from '../components/ImageInput.jsx';
import CouponsTab from './marketing/CouponsTab.jsx';
import TiersTab from './marketing/TiersTab.jsx';
import { dateTime, humanize, money, toIsoOrNull, toLocalInput } from '../utils/format.js';

const orNull = (v) => (v === '' || v === undefined ? null : v);
const optionalInt = z.preprocess((v) => (v === '' || v === null || v === undefined ? null : Number(v)), z.number().int('Whole number').min(1, 'Must be at least 1').nullable());

// -------------------------------------------------------------- promotions
const PROMO_TYPES = ['PERCENT_DISCOUNT', 'FIXED_DISCOUNT', 'FREE_TOPPING', 'BONUS_POINTS'];
const promotionSchema = z
  .object({
    title: z.string().trim().min(1, 'Title is required').max(150),
    description: z.string().max(2000),
    bannerUrl: z.string().max(500),
    type: z.enum(PROMO_TYPES),
    value: z.coerce.number({ invalid_type_error: 'Enter a value' }).min(0),
    minOrder: z.coerce.number({ invalid_type_error: 'Enter an amount' }).min(0),
    memberOnly: z.boolean(),
    usageLimit: optionalInt,
    startsAt: z.string().min(1, 'Start is required'),
    endsAt: z.string().min(1, 'End is required'),
    active: z.boolean(),
    productIds: z.array(z.string()),
    outletIds: z.array(z.string()),
  })
  .superRefine((v, ctx) => {
    if (v.startsAt && v.endsAt && new Date(v.endsAt) <= new Date(v.startsAt)) {
      ctx.addIssue({ code: 'custom', path: ['endsAt'], message: 'Must be after the start' });
    }
    if (v.type === 'PERCENT_DISCOUNT' && (v.value <= 0 || v.value > 100)) {
      ctx.addIssue({ code: 'custom', path: ['value'], message: 'A percentage must be between 1 and 100' });
    }
    if (v.type === 'FIXED_DISCOUNT' && v.value <= 0) {
      ctx.addIssue({ code: 'custom', path: ['value'], message: 'Must be greater than 0' });
    }
    if (v.type === 'BONUS_POINTS' && (!Number.isInteger(v.value) || v.value <= 0)) {
      ctx.addIssue({ code: 'custom', path: ['value'], message: 'Whole number of points greater than 0' });
    }
  });

function PromotionDialog({ open, promotion, onClose }) {
  const products = useQuery({ queryKey: ['products', 'all'], queryFn: () => get('/admin/catalog/products', { size: 100 }), enabled: open });
  const outlets = useQuery({ queryKey: ['outlets'], queryFn: () => get('/admin/outlets'), enabled: open });
  const form = useZodForm(promotionSchema, {});
  useEffect(() => {
    if (!open) return;
    const now = new Date();
    const inAMonth = new Date(now.getTime() + 30 * 86400000);
    form.reset({
      title: promotion?.title ?? '',
      description: promotion?.description ?? '',
      bannerUrl: promotion?.bannerUrl ?? '',
      type: promotion?.type ?? 'PERCENT_DISCOUNT',
      value: promotion?.value ?? 10,
      minOrder: promotion?.minOrder ?? 0,
      memberOnly: promotion?.memberOnly ?? false,
      usageLimit: promotion?.usageLimit ?? '',
      startsAt: toLocalInput((promotion?.startsAt ?? now.toISOString())),
      endsAt: toLocalInput((promotion?.endsAt ?? inAMonth.toISOString())),
      active: promotion?.active ?? true,
      productIds: promotion?.productIds ?? [],
      outletIds: promotion?.outletIds ?? [],
    });
  }, [open, promotion, form]);

  const type = form.watch('type');
  const save = useApiMutation(
    (v) => {
      const body = { ...v, description: orNull(v.description), bannerUrl: orNull(v.bannerUrl), startsAt: toIsoOrNull(v.startsAt), endsAt: toIsoOrNull(v.endsAt) };
      return promotion ? put(`/admin/promotions/${promotion.id}`, body) : post('/admin/promotions', body);
    },
    { invalidate: [['promotions']], success: 'Promotion saved', onSuccess: onClose },
  );

  const valueLabel = { PERCENT_DISCOUNT: 'Percent off (1–100)', FIXED_DISCOUNT: 'Amount off (USD)', FREE_TOPPING: 'Value (not used)', BONUS_POINTS: 'Bonus points' }[type];
  return (
    <FormDialog open={open} title={promotion ? 'Edit promotion' : 'New promotion'} onClose={onClose} submitting={save.isPending} onSubmit={form.handleSubmit((v) => save.mutate(v))} maxWidth="md">
      <TextInput control={form.control} name="title" label="Title" />
      <TextInput control={form.control} name="description" label="Description" multiline minRows={2} />
      <ImageInput control={form.control} name="bannerUrl" label="Banner image URL" folder="promotions" />
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        <SelectInput control={form.control} name="type" label="Type" options={PROMO_TYPES.map((t) => ({ value: t, label: humanize(t) }))} />
        <TextInput control={form.control} name="value" label={valueLabel} type="number" slotProps={{ htmlInput: { step: '0.01' } }} disabled={type === 'FREE_TOPPING'} />
        <TextInput control={form.control} name="minOrder" label="Minimum order (USD)" type="number" slotProps={{ htmlInput: { step: '0.01' } }} />
      </Stack>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        <TextInput control={form.control} name="startsAt" label="Starts" type="datetime-local" />
        <TextInput control={form.control} name="endsAt" label="Ends" type="datetime-local" />
        <TextInput control={form.control} name="usageLimit" label="Usage limit" type="number" helper="Empty = unlimited" />
      </Stack>
      <MultiSelectInput control={form.control} name="productIds" label="Only these products" options={(products.data?.items ?? []).map((p) => ({ value: p.id, label: p.name }))} helper="Leave empty for all products" />
      <MultiSelectInput control={form.control} name="outletIds" label="Only these outlets" options={(outlets.data ?? []).map((o) => ({ value: o.id, label: o.name }))} helper="Leave empty for all outlets" />
      <Stack direction="row" spacing={2}>
        <SwitchInput control={form.control} name="memberOnly" label="Members only" />
        <SwitchInput control={form.control} name="active" label="Active" />
      </Stack>
    </FormDialog>
  );
}

function PromotionsTab() {
  const [editing, setEditing] = useState(undefined);
  const { data, isFetching } = useQuery({ queryKey: ['promotions'], queryFn: () => get('/admin/promotions') });
  return (
    <>
      <Stack direction="row" justifyContent="flex-end" sx={{ mb: 2 }}>
        <Button variant="contained" onClick={() => setEditing(null)}>New promotion</Button>
      </Stack>
      <DataTable
        loading={isFetching}
        rows={data ?? []}
        columns={[
          { key: 'title', label: 'Promotion', render: (p) => <Typography variant="body2" fontWeight={600}>{p.title}</Typography> },
          { key: 'type', label: 'Type', render: (p) => humanize(p.type) },
          { key: 'value', label: 'Value', align: 'right', render: (p) => (p.type === 'PERCENT_DISCOUNT' ? `${p.value}%` : p.type === 'FIXED_DISCOUNT' ? money(p.value) : p.type === 'BONUS_POINTS' ? `${p.value} pts` : '—') },
          { key: 'window', label: 'Runs', render: (p) => `${dateTime(p.startsAt)} → ${dateTime(p.endsAt)}` },
          { key: 'usageCount', label: 'Used', align: 'right', render: (p) => (p.usageLimit ? `${p.usageCount}/${p.usageLimit}` : p.usageCount) },
          { key: 'active', label: 'Status', render: (p) => <StatusChip status={p.active ? 'ACTIVE' : 'INACTIVE'} /> },
          { key: 'actions', label: '', align: 'right', render: (p) => <Button size="small" onClick={() => setEditing(p)}>Edit</Button> },
        ]}
      />
      <PromotionDialog open={editing !== undefined} promotion={editing} onClose={() => setEditing(undefined)} />
    </>
  );
}

// ----------------------------------------------------------------- rewards
const rewardSchema = z.object({
  name: z.string().trim().min(1, 'Name is required').max(150),
  description: z.string().max(500),
  costBubbles: z.coerce.number().int('Whole number').min(1, 'At least 1'),
  type: z.enum(['FREE_DRINK', 'FREE_TOPPING', 'FIXED_DISCOUNT']),
  value: z.coerce.number().min(0),
  validityDays: z.coerce.number().int().min(1).max(365),
  active: z.boolean(),
});

function RewardDialog({ open, reward, onClose }) {
  const form = useZodForm(rewardSchema, {});
  useEffect(() => {
    if (open) {
      form.reset({
        name: reward?.name ?? '',
        description: reward?.description ?? '',
        costBubbles: reward?.costBubbles ?? 10,
        type: reward?.type ?? 'FIXED_DISCOUNT',
        value: reward?.value ?? 0,
        validityDays: reward?.validityDays ?? 30,
        active: reward?.active ?? true,
      });
    }
  }, [open, reward, form]);
  const type = form.watch('type');
  const save = useApiMutation(
    (v) => {
      const body = { ...v, description: orNull(v.description) };
      return reward ? put(`/admin/rewards/${reward.id}`, body) : post('/admin/rewards', body);
    },
    { invalidate: [['rewards']], success: 'Reward saved', onSuccess: onClose },
  );
  return (
    <FormDialog open={open} title={reward ? 'Edit reward' : 'New reward'} onClose={onClose} submitting={save.isPending} onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <TextInput control={form.control} name="name" label="Name" />
      <TextInput control={form.control} name="description" label="Description" />
      <SelectInput control={form.control} name="type" label="Type" options={['FREE_DRINK', 'FREE_TOPPING', 'FIXED_DISCOUNT'].map((t) => ({ value: t, label: humanize(t) }))} />
      <Stack direction="row" spacing={2}>
        <TextInput control={form.control} name="costBubbles" label="Cost (Reward Bubbles)" type="number" />
        <TextInput control={form.control} name="value" label="Discount amount (USD)" type="number" slotProps={{ htmlInput: { step: '0.01' } }} disabled={type !== 'FIXED_DISCOUNT'} />
        <TextInput control={form.control} name="validityDays" label="Valid for (days)" type="number" />
      </Stack>
      <SwitchInput control={form.control} name="active" label="Active" />
    </FormDialog>
  );
}

function RewardsTab() {
  const [editing, setEditing] = useState(undefined);
  const { data, isFetching } = useQuery({ queryKey: ['rewards'], queryFn: () => get('/admin/rewards') });
  return (
    <>
      <Stack direction="row" justifyContent="flex-end" sx={{ mb: 2 }}>
        <Button variant="contained" onClick={() => setEditing(null)}>New reward</Button>
      </Stack>
      <DataTable
        loading={isFetching}
        rows={data ?? []}
        columns={[
          { key: 'name', label: 'Reward' },
          { key: 'type', label: 'Type', render: (r) => humanize(r.type) },
          { key: 'costBubbles', label: 'Bubbles', align: 'right' },
          { key: 'value', label: 'Value', align: 'right', render: (r) => (r.type === 'FIXED_DISCOUNT' ? money(r.value) : '—') },
          { key: 'validityDays', label: 'Valid (days)', align: 'right' },
          { key: 'active', label: 'Status', render: (r) => <StatusChip status={r.active ? 'ACTIVE' : 'INACTIVE'} /> },
          { key: 'actions', label: '', align: 'right', render: (r) => <Button size="small" onClick={() => setEditing(r)}>Edit</Button> },
        ]}
      />
      <RewardDialog open={editing !== undefined} reward={editing} onClose={() => setEditing(undefined)} />
    </>
  );
}

// ----------------------------------------------------------------- banners
const bannerSchema = z
  .object({
    title: z.string().trim().min(1, 'Title is required').max(150),
    text: z.string().max(500),
    imageUrl: z.string().trim().min(1, 'Image URL is required').max(500),
    destination: z.string().max(255),
    sortOrder: z.coerce.number().int('Whole number'),
    active: z.boolean(),
    startsAt: z.string(),
    endsAt: z.string(),
  })
  .refine((v) => !v.startsAt || !v.endsAt || new Date(v.endsAt) > new Date(v.startsAt), { path: ['endsAt'], message: 'Must be after the start' });

function BannerDialog({ open, banner, onClose }) {
  const form = useZodForm(bannerSchema, {});
  useEffect(() => {
    if (open) {
      form.reset({
        title: banner?.title ?? '',
        text: banner?.text ?? '',
        imageUrl: banner?.imageUrl ?? '',
        destination: banner?.destination ?? '',
        sortOrder: banner?.sortOrder ?? 0,
        active: banner?.active ?? true,
        startsAt: toLocalInput(banner?.startsAt),
        endsAt: toLocalInput(banner?.endsAt),
      });
    }
  }, [open, banner, form]);
  const save = useApiMutation(
    (v) => {
      const body = { ...v, text: orNull(v.text), destination: orNull(v.destination), startsAt: toIsoOrNull(v.startsAt), endsAt: toIsoOrNull(v.endsAt) };
      return banner ? put(`/admin/banners/${banner.id}`, body) : post('/admin/banners', body);
    },
    { invalidate: [['banners']], success: 'Banner saved', onSuccess: onClose },
  );
  return (
    <FormDialog open={open} title={banner ? 'Edit banner' : 'New banner'} onClose={onClose} submitting={save.isPending} onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <TextInput control={form.control} name="title" label="Title" />
      <TextInput control={form.control} name="text" label="Text" />
      <ImageInput control={form.control} name="imageUrl" label="Image URL" folder="banners" />
      <TextInput control={form.control} name="destination" label="Destination (e.g. mori://menu)" />
      <Stack direction="row" spacing={2}>
        <TextInput control={form.control} name="startsAt" label="Show from" type="datetime-local" />
        <TextInput control={form.control} name="endsAt" label="Show until" type="datetime-local" />
        <TextInput control={form.control} name="sortOrder" label="Order" type="number" />
      </Stack>
      <SwitchInput control={form.control} name="active" label="Active" />
    </FormDialog>
  );
}

function BannersTab() {
  const [editing, setEditing] = useState(undefined);
  const [deleting, setDeleting] = useState(null);
  const { data, isFetching } = useQuery({ queryKey: ['banners'], queryFn: () => get('/admin/banners') });
  const remove = useApiMutation((id) => del(`/admin/banners/${id}`), { invalidate: [['banners']], success: 'Banner deleted', onSuccess: () => setDeleting(null) });
  return (
    <>
      <Stack direction="row" justifyContent="flex-end" sx={{ mb: 2 }}>
        <Button variant="contained" onClick={() => setEditing(null)}>New banner</Button>
      </Stack>
      <DataTable
        loading={isFetching}
        rows={data ?? []}
        columns={[
          { key: 'title', label: 'Banner', render: (b) => <Typography variant="body2" fontWeight={600}>{b.title}</Typography> },
          { key: 'destination', label: 'Destination' },
          { key: 'sortOrder', label: 'Order', align: 'right' },
          { key: 'active', label: 'Status', render: (b) => <StatusChip status={b.active ? 'ACTIVE' : 'INACTIVE'} /> },
          {
            key: 'actions',
            label: '',
            align: 'right',
            render: (b) => (
              <Stack direction="row" spacing={1} justifyContent="flex-end">
                <Button size="small" onClick={() => setEditing(b)}>Edit</Button>
                <Button size="small" color="error" onClick={() => setDeleting(b)}>Delete</Button>
              </Stack>
            ),
          },
        ]}
      />
      <BannerDialog open={editing !== undefined} banner={editing} onClose={() => setEditing(undefined)} />
      <ConfirmDialog open={Boolean(deleting)} title="Delete banner" message={`Delete "${deleting?.title ?? ''}"? It disappears from the app immediately.`} danger busy={remove.isPending} onClose={() => setDeleting(null)} onConfirm={() => remove.mutate(deleting.id)} />
    </>
  );
}

// ------------------------------------------------------------ loyalty rules
const rulesSchema = z.object({
  pointsPerUnit: z.coerce.number().int('Whole number').min(0),
  bubblesPerUnit: z.coerce.number().int('Whole number').min(0),
  redeemPointsPerUnit: z.coerce.number().int('Whole number').min(1, 'At least 1'),
  pointsExpiryDays: optionalInt,
});

function LoyaltyRulesForm({ rules }) {
  const form = useZodForm(rulesSchema, { ...rules, pointsExpiryDays: rules.pointsExpiryDays ?? '' });
  const save = useApiMutation((v) => put('/admin/loyalty/rules', v), { invalidate: [['loyalty-rules']], success: 'Loyalty rules saved' });
  return (
    <Box component="form" noValidate onSubmit={form.handleSubmit((v) => save.mutate(v))} sx={{ maxWidth: 480 }}>
      <Stack spacing={2}>
        <Alert severity="info">Rules apply to new orders. Existing balances and past ledger entries never change.</Alert>
        <TextInput control={form.control} name="pointsPerUnit" label="Points earned per $1 spent" type="number" />
        <TextInput control={form.control} name="bubblesPerUnit" label="Reward Bubbles earned per $1 spent" type="number" />
        <TextInput control={form.control} name="redeemPointsPerUnit" label="Points needed to redeem $1" type="number" />
        <TextInput control={form.control} name="pointsExpiryDays" label="Points expire after (days)" type="number" helper="Empty = never expire" />
        <Button type="submit" variant="contained" disabled={save.isPending} sx={{ alignSelf: 'flex-start' }}>
          Save rules
        </Button>
      </Stack>
    </Box>
  );
}

function LoyaltyRulesTab() {
  const { data, isLoading } = useQuery({ queryKey: ['loyalty-rules'], queryFn: () => get('/admin/loyalty/rules') });
  if (isLoading || !data) return <Typography color="text.secondary">Loading…</Typography>;
  // key remounts the form with fresh defaults whenever the saved rules change
  return <LoyaltyRulesForm key={JSON.stringify(data)} rules={data} />;
}

export default function Marketing() {
  const [tab, setTab] = useState(0);
  return (
    <>
      <PageHeader title="Marketing" subtitle="Promotions, coupons, rewards, home banners, loyalty rules and membership tiers" />
      <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 2 }} variant="scrollable">
        <Tab label="Promotions" />
        <Tab label="Coupons" />
        <Tab label="Rewards" />
        <Tab label="Banners" />
        <Tab label="Loyalty rules" />
        <Tab label="Membership tiers" />
      </Tabs>
      {tab === 0 && <PromotionsTab />}
      {tab === 1 && <CouponsTab />}
      {tab === 2 && <RewardsTab />}
      {tab === 3 && <BannersTab />}
      {tab === 4 && <LoyaltyRulesTab />}
      {tab === 5 && <TiersTab />}
    </>
  );
}
