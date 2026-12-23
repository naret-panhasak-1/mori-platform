import { useEffect, useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Accordion, AccordionDetails, AccordionSummary, Box, Button, Chip, MenuItem, Stack, Tab, Tabs, TextField, Typography } from '@mui/material';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import { z } from 'zod';
import { get, post, put } from '../api/client.js';
import PageHeader from '../components/PageHeader.jsx';
import DataTable from '../components/DataTable.jsx';
import StatusChip from '../components/StatusChip.jsx';
import FormDialog from '../components/FormDialog.jsx';
import useApiMutation from '../components/useApiMutation.js';
import useZodForm from '../components/useZodForm.js';
import { MultiSelectInput, SelectInput, SwitchInput, TextInput } from '../components/fields.jsx';
import ImageInput from '../components/ImageInput.jsx';
import useDebounced from '../utils/useDebounced.js';
import { errorMessage, humanize, money } from '../utils/format.js';

const blankToNull = (v) => (v === '' || v === undefined ? null : v);

// ---------------------------------------------------------------- products
const productSchema = z.object({
  name: z.string().trim().min(1, 'Name is required').max(150),
  categoryId: z.string().min(1, 'Choose a category'),
  description: z.string().max(2000),
  imageUrl: z.string().max(500),
  basePrice: z.coerce.number({ invalid_type_error: 'Enter a price' }).min(0, 'Price cannot be negative'),
  sortOrder: z.coerce.number().int('Whole number'),
  featured: z.boolean(),
  active: z.boolean(),
  optionGroupIds: z.array(z.string()),
});

function ProductDialog({ open, product, categories, groups, onClose }) {
  const form = useZodForm(productSchema, {});
  useEffect(() => {
    if (!open) return;
    form.reset({
      name: product?.name ?? '',
      categoryId: product?.categoryId ?? '',
      description: product?.description ?? '',
      imageUrl: product?.imageUrl ?? '',
      basePrice: product?.basePrice ?? 0,
      sortOrder: product?.sortOrder ?? 0,
      featured: product?.featured ?? false,
      active: product?.active ?? true,
      optionGroupIds: product?.optionGroupIds ?? [],
    });
  }, [open, product, form]);

  const save = useApiMutation(
    (values) => {
      const body = { ...values, description: blankToNull(values.description), imageUrl: blankToNull(values.imageUrl) };
      return product ? put(`/admin/catalog/products/${product.id}`, body) : post('/admin/catalog/products', body);
    },
    { invalidate: [['products']], success: 'Product saved', onSuccess: onClose },
  );

  return (
    <FormDialog open={open} title={product ? 'Edit product' : 'New product'} onClose={onClose} submitting={save.isPending} onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <TextInput control={form.control} name="name" label="Name" />
      <SelectInput control={form.control} name="categoryId" label="Category" options={categories.map((c) => ({ value: c.id, label: c.name }))} />
      <TextInput control={form.control} name="description" label="Description" multiline minRows={2} />
      <ImageInput control={form.control} name="imageUrl" label="Image URL" folder="products" />
      <Stack direction="row" spacing={2}>
        <TextInput control={form.control} name="basePrice" label="Base price (USD)" type="number" slotProps={{ htmlInput: { step: '0.01', min: 0 } }} />
        <TextInput control={form.control} name="sortOrder" label="Sort order" type="number" />
      </Stack>
      <MultiSelectInput control={form.control} name="optionGroupIds" label="Option groups (size, sugar, ice, toppings)" options={groups.map((g) => ({ value: g.id, label: `${g.name} (${humanize(g.type)})` }))} />
      <Stack direction="row" spacing={2}>
        <SwitchInput control={form.control} name="featured" label="Featured on home" />
        <SwitchInput control={form.control} name="active" label="Active" />
      </Stack>
    </FormDialog>
  );
}

function AvailabilityDialog({ product, outlets, onClose }) {
  const [outletId, setOutletId] = useState('');
  const [available, setAvailable] = useState(true);
  const save = useApiMutation(() => put(`/admin/catalog/products/${product.id}/availability`, { outletId, available }), {
    success: 'Availability updated',
    onSuccess: onClose,
  });
  return (
    <FormDialog
      open={Boolean(product)}
      title={product ? `Availability: ${product.name}` : ''}
      onClose={onClose}
      submitting={save.isPending}
      onSubmit={(e) => {
        e.preventDefault();
        if (outletId) save.mutate();
      }}
    >
      <TextField select size="small" fullWidth label="Outlet" value={outletId} onChange={(e) => setOutletId(e.target.value)}>
        {outlets.map((o) => (
          <MenuItem key={o.id} value={o.id}>
            {o.name}
          </MenuItem>
        ))}
      </TextField>
      <TextField select size="small" fullWidth label="At this outlet" value={available ? 'yes' : 'no'} onChange={(e) => setAvailable(e.target.value === 'yes')}>
        <MenuItem value="yes">Available</MenuItem>
        <MenuItem value="no">Sold out / hidden</MenuItem>
      </TextField>
    </FormDialog>
  );
}

function ProductsTab({ categories, groups }) {
  const [filters, setFilters] = useState({ q: '', categoryId: '' });
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [editing, setEditing] = useState(undefined); // undefined closed, null new, object edit
  const [availabilityFor, setAvailabilityFor] = useState(null);
  const q = useDebounced(filters.q);
  const outlets = useQuery({ queryKey: ['outlets'], queryFn: () => get('/admin/outlets') });
  const params = { q, categoryId: filters.categoryId, page, size };
  const { data, isFetching } = useQuery({ queryKey: ['products', params], queryFn: () => get('/admin/catalog/products', params), placeholderData: keepPreviousData });
  const categoryName = Object.fromEntries(categories.map((c) => [c.id, c.name]));

  return (
    <>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ mb: 2 }}>
        <TextField size="small" label="Search" value={filters.q} onChange={(e) => { setFilters((f) => ({ ...f, q: e.target.value })); setPage(0); }} />
        <TextField select size="small" label="Category" value={filters.categoryId} sx={{ minWidth: 180 }} onChange={(e) => { setFilters((f) => ({ ...f, categoryId: e.target.value })); setPage(0); }}>
          <MenuItem value="">All</MenuItem>
          {categories.map((c) => (
            <MenuItem key={c.id} value={c.id}>
              {c.name}
            </MenuItem>
          ))}
        </TextField>
        <Box sx={{ flexGrow: 1 }} />
        <Button variant="contained" onClick={() => setEditing(null)}>
          New product
        </Button>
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
          { key: 'name', label: 'Name', render: (p) => <Typography variant="body2" fontWeight={600}>{p.name}</Typography> },
          { key: 'categoryId', label: 'Category', render: (p) => categoryName[p.categoryId] ?? '—' },
          { key: 'basePrice', label: 'Price', align: 'right', render: (p) => money(p.basePrice) },
          { key: 'featured', label: 'Featured', render: (p) => (p.featured ? <Chip size="small" label="Featured" color="secondary" /> : '') },
          { key: 'active', label: 'Status', render: (p) => <StatusChip status={p.active ? 'ACTIVE' : 'INACTIVE'} /> },
          {
            key: 'actions',
            label: '',
            align: 'right',
            render: (p) => (
              <Stack direction="row" spacing={1} justifyContent="flex-end">
                <Button size="small" onClick={() => setAvailabilityFor(p)}>Availability</Button>
                <Button size="small" onClick={() => setEditing(p)}>Edit</Button>
              </Stack>
            ),
          },
        ]}
      />
      <ProductDialog open={editing !== undefined} product={editing} categories={categories} groups={groups} onClose={() => setEditing(undefined)} />
      <AvailabilityDialog product={availabilityFor} outlets={outlets.data ?? []} onClose={() => setAvailabilityFor(null)} />
    </>
  );
}

// -------------------------------------------------------------- categories
const categorySchema = z.object({
  name: z.string().trim().min(1, 'Name is required').max(100),
  sortOrder: z.coerce.number().int('Whole number'),
  active: z.boolean(),
});

function CategoryDialog({ open, category, onClose }) {
  const form = useZodForm(categorySchema, {});
  useEffect(() => {
    if (open) form.reset({ name: category?.name ?? '', sortOrder: category?.sortOrder ?? 0, active: category?.active ?? true });
  }, [open, category, form]);
  const save = useApiMutation((v) => (category ? put(`/admin/catalog/categories/${category.id}`, v) : post('/admin/catalog/categories', v)), {
    invalidate: [['categories']],
    success: 'Category saved',
    onSuccess: onClose,
  });
  return (
    <FormDialog open={open} title={category ? 'Edit category' : 'New category'} onClose={onClose} submitting={save.isPending} onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <TextInput control={form.control} name="name" label="Name" />
      <TextInput control={form.control} name="sortOrder" label="Sort order" type="number" />
      <SwitchInput control={form.control} name="active" label="Active" />
    </FormDialog>
  );
}

function CategoriesTab({ categories }) {
  const [editing, setEditing] = useState(undefined);
  return (
    <>
      <Stack direction="row" justifyContent="flex-end" sx={{ mb: 2 }}>
        <Button variant="contained" onClick={() => setEditing(null)}>New category</Button>
      </Stack>
      <DataTable
        rows={categories}
        columns={[
          { key: 'name', label: 'Name' },
          { key: 'sortOrder', label: 'Order', align: 'right' },
          { key: 'active', label: 'Status', render: (c) => <StatusChip status={c.active ? 'ACTIVE' : 'INACTIVE'} /> },
          { key: 'actions', label: '', align: 'right', render: (c) => <Button size="small" onClick={() => setEditing(c)}>Edit</Button> },
        ]}
      />
      <CategoryDialog open={editing !== undefined} category={editing} onClose={() => setEditing(undefined)} />
    </>
  );
}

// ----------------------------------------------------------- option groups
const groupSchema = z
  .object({
    name: z.string().trim().min(1, 'Name is required').max(100),
    type: z.enum(['SIZE', 'SUGAR', 'ICE', 'TOPPING']),
    minSelect: z.coerce.number().int().min(0),
    maxSelect: z.coerce.number().int().min(1),
  })
  .refine((v) => v.maxSelect >= v.minSelect, { path: ['maxSelect'], message: 'Must be at least the minimum' });

function GroupDialog({ open, group, onClose }) {
  const form = useZodForm(groupSchema, {});
  useEffect(() => {
    if (open) form.reset({ name: group?.name ?? '', type: group?.type ?? 'SIZE', minSelect: group?.minSelect ?? 0, maxSelect: group?.maxSelect ?? 1 });
  }, [open, group, form]);
  const save = useApiMutation((v) => (group ? put(`/admin/catalog/option-groups/${group.id}`, v) : post('/admin/catalog/option-groups', v)), {
    invalidate: [['option-groups']],
    success: 'Option group saved',
    onSuccess: onClose,
  });
  return (
    <FormDialog open={open} title={group ? 'Edit option group' : 'New option group'} onClose={onClose} submitting={save.isPending} onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <TextInput control={form.control} name="name" label="Name (e.g. Sugar level)" />
      <SelectInput control={form.control} name="type" label="Type" options={['SIZE', 'SUGAR', 'ICE', 'TOPPING'].map((t) => ({ value: t, label: humanize(t) }))} />
      <Stack direction="row" spacing={2}>
        <TextInput control={form.control} name="minSelect" label="Min choices" type="number" helper="0 = optional" />
        <TextInput control={form.control} name="maxSelect" label="Max choices" type="number" />
      </Stack>
    </FormDialog>
  );
}

const optionSchema = z.object({
  name: z.string().trim().min(1, 'Name is required').max(100),
  priceDelta: z.coerce.number({ invalid_type_error: 'Enter an amount' }),
  sortOrder: z.coerce.number().int('Whole number'),
  active: z.boolean(),
});

function OptionDialog({ target, onClose }) {
  const open = Boolean(target);
  const option = target?.option;
  const form = useZodForm(optionSchema, {});
  useEffect(() => {
    if (open) form.reset({ name: option?.name ?? '', priceDelta: option?.priceDelta ?? 0, sortOrder: option?.sortOrder ?? 0, active: option?.active ?? true });
  }, [open, option, form]);
  const save = useApiMutation((v) => (option ? put(`/admin/catalog/options/${option.id}`, v) : post(`/admin/catalog/option-groups/${target.group.id}/options`, v)), {
    invalidate: [['option-groups']],
    success: 'Option saved',
    onSuccess: onClose,
  });
  return (
    <FormDialog open={open} title={option ? 'Edit option' : `New option for ${target?.group.name ?? ''}`} onClose={onClose} submitting={save.isPending} onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <TextInput control={form.control} name="name" label="Name" />
      <TextInput control={form.control} name="priceDelta" label="Extra price (USD)" type="number" slotProps={{ htmlInput: { step: '0.01' } }} />
      <TextInput control={form.control} name="sortOrder" label="Sort order" type="number" />
      <SwitchInput control={form.control} name="active" label="Active" />
    </FormDialog>
  );
}

function OptionGroupsTab({ groups }) {
  const [editingGroup, setEditingGroup] = useState(undefined);
  const [optionTarget, setOptionTarget] = useState(null);
  return (
    <>
      <Stack direction="row" justifyContent="flex-end" sx={{ mb: 2 }}>
        <Button variant="contained" onClick={() => setEditingGroup(null)}>New option group</Button>
      </Stack>
      {groups.map((group) => (
        <Accordion key={group.id} variant="outlined" disableGutters>
          <AccordionSummary expandIcon={<ExpandMoreIcon />}>
            <Stack direction="row" spacing={1.5} alignItems="center">
              <Typography fontWeight={600}>{group.name}</Typography>
              <Chip size="small" label={humanize(group.type)} />
              <Typography variant="body2" color="text.secondary">
                choose {group.minSelect}–{group.maxSelect}
              </Typography>
            </Stack>
          </AccordionSummary>
          <AccordionDetails>
            <Stack direction="row" spacing={1} sx={{ mb: 1 }}>
              <Button size="small" onClick={() => setEditingGroup(group)}>Edit group</Button>
              <Button size="small" variant="outlined" onClick={() => setOptionTarget({ group })}>Add option</Button>
            </Stack>
            <DataTable
              rows={group.options}
              empty="No options yet"
              columns={[
                { key: 'name', label: 'Option' },
                { key: 'priceDelta', label: 'Extra price', align: 'right', render: (o) => money(o.priceDelta) },
                { key: 'active', label: 'Status', render: (o) => <StatusChip status={o.active ? 'ACTIVE' : 'INACTIVE'} /> },
                { key: 'actions', label: '', align: 'right', render: (o) => <Button size="small" onClick={() => setOptionTarget({ group, option: o })}>Edit</Button> },
              ]}
            />
          </AccordionDetails>
        </Accordion>
      ))}
      <GroupDialog open={editingGroup !== undefined} group={editingGroup} onClose={() => setEditingGroup(undefined)} />
      <OptionDialog target={optionTarget} onClose={() => setOptionTarget(null)} />
    </>
  );
}

export default function Menu() {
  const [tab, setTab] = useState(0);
  const categories = useQuery({ queryKey: ['categories'], queryFn: () => get('/admin/catalog/categories') });
  const groups = useQuery({ queryKey: ['option-groups'], queryFn: () => get('/admin/catalog/option-groups') });
  const failed = categories.error || groups.error;
  return (
    <>
      <PageHeader title="Menu" subtitle="Products, categories and customization options. Items are switched off, never deleted." />
      {failed && <Typography color="error">{errorMessage(failed)}</Typography>}
      <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 2 }}>
        <Tab label="Products" />
        <Tab label="Categories" />
        <Tab label="Option groups" />
      </Tabs>
      {tab === 0 && <ProductsTab categories={categories.data ?? []} groups={groups.data ?? []} />}
      {tab === 1 && <CategoriesTab categories={categories.data ?? []} />}
      {tab === 2 && <OptionGroupsTab groups={groups.data ?? []} />}
    </>
  );
}
