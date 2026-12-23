import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, MenuItem, Stack, Switch, TextField, Typography } from '@mui/material';
import { z } from 'zod';
import { del, get, post, put } from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';
import PageHeader from '../components/PageHeader.jsx';
import DataTable from '../components/DataTable.jsx';
import StatusChip from '../components/StatusChip.jsx';
import FormDialog from '../components/FormDialog.jsx';
import useApiMutation from '../components/useApiMutation.js';
import useZodForm from '../components/useZodForm.js';
import { SelectInput, SwitchInput, TextInput } from '../components/fields.jsx';
import { humanize } from '../utils/format.js';

const hoursSchema = z.string().refine((value) => {
  try {
    const parsed = JSON.parse(value);
    return parsed !== null && typeof parsed === 'object' && !Array.isArray(parsed);
  } catch {
    return false;
  }
}, 'Must be a JSON object, e.g. {"daily":"08:00-21:00"}');

const outletSchema = z.object({
  name: z.string().trim().min(1, 'Name is required').max(150),
  address: z.string().trim().min(1, 'Address is required').max(500),
  city: z.string().max(100),
  district: z.string().max(100),
  phone: z.string().max(32),
  latitude: z.coerce.number({ invalid_type_error: 'Enter a latitude' }).min(-90).max(90),
  longitude: z.coerce.number({ invalid_type_error: 'Enter a longitude' }).min(-180).max(180),
  status: z.enum(['ACTIVE', 'INACTIVE', 'CLOSED_TEMPORARILY']),
  pickupEnabled: z.boolean(),
  selfOrderEnabled: z.boolean(),
  prepMinutes: z.coerce.number().int().min(1).max(240),
  openingHours: hoursSchema,
});

function OutletDialog({ open, outlet, onClose }) {
  const form = useZodForm(outletSchema, {});
  useEffect(() => {
    if (!open) return;
    form.reset({
      name: outlet?.name ?? '',
      address: outlet?.address ?? '',
      city: outlet?.city ?? 'Phnom Penh',
      district: outlet?.district ?? '',
      phone: outlet?.phone ?? '',
      latitude: outlet?.latitude ?? 11.5564,
      longitude: outlet?.longitude ?? 104.9282,
      status: outlet?.status ?? 'ACTIVE',
      pickupEnabled: outlet?.pickupEnabled ?? true,
      selfOrderEnabled: outlet?.selfOrderEnabled ?? true,
      prepMinutes: outlet?.prepMinutes ?? 10,
      openingHours: JSON.stringify(outlet?.openingHours ?? { daily: '08:00-21:00' }),
    });
  }, [open, outlet, form]);

  const save = useApiMutation(
    (v) => {
      const body = { ...v, openingHours: JSON.parse(v.openingHours), city: v.city || null, district: v.district || null, phone: v.phone || null };
      return outlet ? put(`/admin/outlets/${outlet.id}`, body) : post('/admin/outlets', body);
    },
    { invalidate: [['outlets']], success: 'Outlet saved', onSuccess: onClose },
  );

  return (
    <FormDialog open={open} title={outlet ? 'Edit outlet' : 'New outlet'} onClose={onClose} submitting={save.isPending} onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <TextInput control={form.control} name="name" label="Name" />
      <TextInput control={form.control} name="address" label="Address" />
      <Stack direction="row" spacing={2}>
        <TextInput control={form.control} name="city" label="City" />
        <TextInput control={form.control} name="district" label="District" />
      </Stack>
      <Stack direction="row" spacing={2}>
        <TextInput control={form.control} name="latitude" label="Latitude" type="number" slotProps={{ htmlInput: { step: 'any' } }} />
        <TextInput control={form.control} name="longitude" label="Longitude" type="number" slotProps={{ htmlInput: { step: 'any' } }} />
      </Stack>
      <Stack direction="row" spacing={2}>
        <TextInput control={form.control} name="phone" label="Phone" />
        <TextInput control={form.control} name="prepMinutes" label="Preparation minutes" type="number" />
      </Stack>
      <SelectInput control={form.control} name="status" label="Status" options={['ACTIVE', 'INACTIVE', 'CLOSED_TEMPORARILY'].map((s) => ({ value: s, label: humanize(s) }))} />
      <TextInput control={form.control} name="openingHours" label="Opening hours (JSON)" helper='e.g. {"daily":"08:00-21:00"}' />
      <Stack direction="row" spacing={2}>
        <SwitchInput control={form.control} name="pickupEnabled" label="Pickup" />
        <SwitchInput control={form.control} name="selfOrderEnabled" label="Self order" />
      </Stack>
    </FormDialog>
  );
}

function ManageDialog({ outlet, onClose }) {
  const { user } = useAuth();
  const isSuper = user.role === 'SUPER_ADMIN';
  const outletId = outlet?.id;
  const [label, setLabel] = useState('');
  const [staffId, setStaffId] = useState('');
  const tables = useQuery({ queryKey: ['tables', outletId], queryFn: () => get(`/admin/outlets/${outletId}/tables`), enabled: Boolean(outletId) });
  const staff = useQuery({ queryKey: ['staff-of', outletId], queryFn: () => get(`/admin/outlets/${outletId}/staff`), enabled: Boolean(outletId) });
  const users = useQuery({ queryKey: ['staff-users'], queryFn: () => get('/admin/users', { size: 100 }), enabled: Boolean(outletId) && isSuper });

  const addTable = useApiMutation(() => post(`/admin/outlets/${outletId}/tables`, { label }), { invalidate: [['tables', outletId]], success: 'Table added', onSuccess: () => setLabel('') });
  const toggleTable = useApiMutation(({ id, active }) => put(`/admin/outlets/tables/${id}`, { active }), { invalidate: [['tables', outletId]] });
  const assign = useApiMutation(() => put(`/admin/outlets/${outletId}/staff/${staffId}`), { invalidate: [['staff-of', outletId]], success: 'Staff assigned', onSuccess: () => setStaffId('') });
  const unassign = useApiMutation((id) => del(`/admin/outlets/${outletId}/staff/${id}`), { invalidate: [['staff-of', outletId]], success: 'Staff removed' });

  const assignable = (users.data?.items ?? []).filter((u) => ['OUTLET_MANAGER', 'OUTLET_STAFF'].includes(u.role) && !(staff.data ?? []).some((s) => s.userId === u.id));

  return (
    <Dialog open={Boolean(outlet)} onClose={onClose} fullWidth maxWidth="md">
      <DialogTitle>{outlet?.name}</DialogTitle>
      <DialogContent dividers>
        <Stack spacing={3}>
          <Box>
            <Typography variant="subtitle1" fontWeight={600}>Tables (Self Order QR)</Typography>
            <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
              Print the QR token of each table. The customer app resolves it to this outlet and table.
            </Typography>
            <Stack direction="row" spacing={1} sx={{ mb: 1 }}>
              <TextField size="small" label="New table label" value={label} onChange={(e) => setLabel(e.target.value)} />
              <Button variant="outlined" disabled={!label.trim() || addTable.isPending} onClick={() => addTable.mutate()}>Add table</Button>
            </Stack>
            <DataTable
              rows={tables.data ?? []}
              empty="No tables yet"
              columns={[
                { key: 'label', label: 'Table' },
                { key: 'qrToken', label: 'QR token', render: (t) => <code>{t.qrToken}</code> },
                { key: 'active', label: 'Active', render: (t) => <Switch size="small" checked={t.active} onChange={(e) => toggleTable.mutate({ id: t.id, active: e.target.checked })} /> },
              ]}
            />
          </Box>
          <Box>
            <Typography variant="subtitle1" fontWeight={600} sx={{ mb: 1 }}>Staff</Typography>
            <DataTable
              rows={(staff.data ?? []).map((s) => ({ ...s, id: s.userId }))}
              empty="No staff assigned"
              columns={[
                { key: 'fullName', label: 'Name' },
                { key: 'email', label: 'Email' },
                { key: 'role', label: 'Role', render: (s) => <Chip size="small" label={humanize(s.role)} /> },
                ...(isSuper ? [{ key: 'actions', label: '', align: 'right', render: (s) => <Button size="small" color="error" onClick={() => unassign.mutate(s.userId)}>Remove</Button> }] : []),
              ]}
            />
            {isSuper && (
              <Stack direction="row" spacing={1} sx={{ mt: 1 }}>
                <TextField select size="small" label="Assign staff member" value={staffId} onChange={(e) => setStaffId(e.target.value)} sx={{ minWidth: 280 }}>
                  {assignable.map((u) => (
                    <MenuItem key={u.id} value={u.id}>{u.fullName} · {humanize(u.role)}</MenuItem>
                  ))}
                </TextField>
                <Button variant="outlined" disabled={!staffId || assign.isPending} onClick={() => assign.mutate()}>Assign</Button>
              </Stack>
            )}
            {!isSuper && <Typography variant="caption" color="text.secondary">Only a super admin can change staff assignments.</Typography>}
          </Box>
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Close</Button>
      </DialogActions>
    </Dialog>
  );
}

export default function Outlets() {
  const [editing, setEditing] = useState(undefined);
  const [managing, setManaging] = useState(null);
  const { data, isFetching } = useQuery({ queryKey: ['outlets'], queryFn: () => get('/admin/outlets') });
  return (
    <>
      <PageHeader title="Outlets" subtitle="Locations, opening hours, Self Order tables and staff" actions={<Button variant="contained" onClick={() => setEditing(null)}>New outlet</Button>} />
      <DataTable
        loading={isFetching}
        rows={data ?? []}
        columns={[
          { key: 'name', label: 'Name', render: (o) => <Typography variant="body2" fontWeight={600}>{o.name}</Typography> },
          { key: 'address', label: 'Address' },
          { key: 'status', label: 'Status', render: (o) => <StatusChip status={o.status} /> },
          { key: 'pickupEnabled', label: 'Pickup', render: (o) => (o.pickupEnabled ? 'On' : 'Off') },
          { key: 'selfOrderEnabled', label: 'Self order', render: (o) => (o.selfOrderEnabled ? 'On' : 'Off') },
          { key: 'prepMinutes', label: 'Prep (min)', align: 'right' },
          {
            key: 'actions',
            label: '',
            align: 'right',
            render: (o) => (
              <Stack direction="row" spacing={1} justifyContent="flex-end">
                <Button size="small" onClick={() => setManaging(o)}>Tables & staff</Button>
                <Button size="small" onClick={() => setEditing(o)}>Edit</Button>
              </Stack>
            ),
          },
        ]}
      />
      <OutletDialog open={editing !== undefined} outlet={editing} onClose={() => setEditing(undefined)} />
      <ManageDialog outlet={managing} onClose={() => setManaging(null)} />
    </>
  );
}
