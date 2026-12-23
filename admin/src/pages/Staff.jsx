import { useEffect, useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Button, Checkbox, FormControlLabel, FormGroup, FormHelperText, MenuItem, Stack, Switch, TextField, Typography } from '@mui/material';
import { Controller } from 'react-hook-form';
import { z } from 'zod';
import { get, post, put } from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';
import PageHeader from '../components/PageHeader.jsx';
import DataTable from '../components/DataTable.jsx';
import StatusChip from '../components/StatusChip.jsx';
import FormDialog from '../components/FormDialog.jsx';
import ReasonDialog from '../components/ReasonDialog.jsx';
import useApiMutation from '../components/useApiMutation.js';
import useZodForm from '../components/useZodForm.js';
import { SelectInput, TextInput } from '../components/fields.jsx';
import useDebounced from '../utils/useDebounced.js';
import { PERMISSIONS } from '../auth/permissions.js';
import { dateTime, humanize } from '../utils/format.js';

const ROLES = ['SUPER_ADMIN', 'ADMIN', 'OUTLET_MANAGER', 'OUTLET_STAFF'];
const passwordRule = z
  .string()
  .min(10, 'At least 10 characters')
  .max(100)
  .refine((p) => /[A-Za-z]/.test(p) && /\d/.test(p), 'Must include a letter and a digit');

const createSchema = z.object({
  fullName: z.string().trim().min(1, 'Name is required').max(100),
  email: z.string().trim().min(1, 'Email is required').email('Enter a valid email'),
  role: z.enum(ROLES),
  password: passwordRule,
  permissions: z.array(z.string()).optional(),
});

const editSchema = z.object({
  fullName: z.string().trim().min(1, 'Name is required').max(100),
  role: z.enum(ROLES),
  permissions: z.array(z.string()).optional(),
});

const resetSchema = z.object({ newPassword: passwordRule });

function StaffDialog({ open, member, onClose }) {
  const form = useZodForm(member ? editSchema : createSchema, {});
  const [custom, setCustom] = useState(false);
  useEffect(() => {
    if (!open) return;
    const permissions = member?.permissions ?? [];
    form.reset(member ? { fullName: member.fullName ?? '', role: member.role, permissions } : { fullName: '', email: '', role: 'OUTLET_STAFF', password: '', permissions: [] });
    setCustom(Boolean(member?.customPermissions));
  }, [open, member, form]);
  const save = useApiMutation((v) => (member ? put(`/admin/users/${member.id}`, v) : post('/admin/users', v)), {
    invalidate: [['staff']],
    success: member ? 'Account updated' : 'Account created',
    onSuccess: onClose,
  });
  const role = form.watch('role');
  const customizable = role !== 'SUPER_ADMIN';
  const submit = form.handleSubmit((values) => {
    const { permissions, ...rest } = values;
    if (custom && customizable && (permissions ?? []).length === 0) {
      form.setError('permissions', { message: 'Choose at least one permission, or switch back to the role defaults' });
      return;
    }
    // Empty list on update resets to the role's defaults; omitted on create means the same.
    save.mutate({ ...rest, permissions: custom && customizable ? permissions : member ? [] : undefined });
  });
  const roleOptions = ROLES.map((r) => ({ value: r, label: humanize(r) }));
  return (
    <FormDialog open={open} title={member ? `Edit ${member.email}` : 'New back-office user'} onClose={onClose} submitting={save.isPending} onSubmit={submit}>
      <TextInput control={form.control} name="fullName" label="Full name" />
      {!member && <TextInput control={form.control} name="email" label="Email" type="email" autoComplete="off" />}
      <SelectInput control={form.control} name="role" label="Role" options={roleOptions} />
      {!member && <TextInput control={form.control} name="password" label="Initial password" type="password" autoComplete="new-password" helper="10+ characters with a letter and a digit" />}
      {customizable && (
        <>
          <FormControlLabel
            control={<Switch checked={custom} onChange={(e) => setCustom(e.target.checked)} />}
            label="Customize permissions (otherwise the role's defaults apply)"
          />
          {custom && (
            <Controller
              control={form.control}
              name="permissions"
              render={({ field, fieldState }) => (
                <>
                  <FormGroup>
                    {PERMISSIONS.map((p) => (
                      <FormControlLabel
                        key={p}
                        label={humanize(p)}
                        control={
                          <Checkbox
                            checked={(field.value ?? []).includes(p)}
                            onChange={(e) => field.onChange(e.target.checked ? [...(field.value ?? []), p] : (field.value ?? []).filter((x) => x !== p))}
                          />
                        }
                      />
                    ))}
                  </FormGroup>
                  {fieldState.error && <FormHelperText error>{fieldState.error.message}</FormHelperText>}
                </>
              )}
            />
          )}
        </>
      )}
    </FormDialog>
  );
}

function ResetDialog({ member, onClose }) {
  const form = useZodForm(resetSchema, { newPassword: '' });
  useEffect(() => {
    if (member) form.reset({ newPassword: '' });
  }, [member, form]);
  const save = useApiMutation((v) => post(`/admin/users/${member.id}/reset-password`, v), { success: 'Password reset; their sessions were ended', onSuccess: onClose });
  return (
    <FormDialog open={Boolean(member)} title={member ? `Reset password for ${member.email}` : ''} submitLabel="Reset password" onClose={onClose} submitting={save.isPending} onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <TextInput control={form.control} name="newPassword" label="New password" type="password" autoComplete="new-password" />
    </FormDialog>
  );
}

export default function Staff() {
  const { user } = useAuth();
  const [q, setQ] = useState('');
  const [role, setRole] = useState('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [editing, setEditing] = useState(undefined);
  const [resetting, setResetting] = useState(null);
  const [lockTarget, setLockTarget] = useState(null);
  const term = useDebounced(q);
  const params = { q: term, role, page, size };
  const { data, isFetching } = useQuery({ queryKey: ['staff', params], queryFn: () => get('/admin/users', params), placeholderData: keepPreviousData });
  const setStatus = useApiMutation(({ id, status }) => post(`/admin/users/${id}/status`, { status }), { invalidate: [['staff']], success: 'Account updated', onSuccess: () => setLockTarget(null) });

  return (
    <>
      <PageHeader title="Staff" subtitle="Back-office accounts, roles and permissions" actions={<Button variant="contained" onClick={() => setEditing(null)}>New user</Button>} />
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ mb: 2 }}>
        <TextField size="small" label="Name or email" value={q} onChange={(e) => { setQ(e.target.value); setPage(0); }} />
        <TextField select size="small" label="Role" value={role} onChange={(e) => { setRole(e.target.value); setPage(0); }} sx={{ minWidth: 180 }}>
          <MenuItem value="">All</MenuItem>
          {ROLES.map((r) => (
            <MenuItem key={r} value={r}>{humanize(r)}</MenuItem>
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
        columns={[
          { key: 'fullName', label: 'Name', render: (u) => <Typography variant="body2" fontWeight={600}>{u.fullName}</Typography> },
          { key: 'email', label: 'Email' },
          { key: 'role', label: 'Role', render: (u) => humanize(u.role) },
          { key: 'access', label: 'Access', render: (u) => (u.customPermissions ? 'Custom' : 'Role defaults') },
          { key: 'status', label: 'Status', render: (u) => <StatusChip status={u.status} /> },
          { key: 'lastLoginAt', label: 'Last login', render: (u) => dateTime(u.lastLoginAt) || '—' },
          {
            key: 'actions',
            label: '',
            align: 'right',
            render: (u) => (
              <Stack direction="row" spacing={1} justifyContent="flex-end">
                <Button size="small" onClick={() => setEditing(u)} disabled={u.id === user.id}>Edit</Button>
                <Button size="small" onClick={() => setResetting(u)}>Reset password</Button>
                <Button size="small" color={u.status === 'LOCKED' ? 'primary' : 'error'} disabled={u.id === user.id} onClick={() => setLockTarget(u)}>
                  {u.status === 'LOCKED' ? 'Unlock' : 'Lock'}
                </Button>
              </Stack>
            ),
          },
        ]}
      />
      <StaffDialog open={editing !== undefined} member={editing} onClose={() => setEditing(undefined)} />
      <ResetDialog member={resetting} onClose={() => setResetting(null)} />
      <ReasonDialog
        open={Boolean(lockTarget)}
        title={lockTarget?.status === 'LOCKED' ? 'Unlock account' : 'Lock account'}
        message={lockTarget ? `${lockTarget.email}` : ''}
        confirmLabel={lockTarget?.status === 'LOCKED' ? 'Unlock' : 'Lock'}
        danger={lockTarget?.status !== 'LOCKED'}
        busy={setStatus.isPending}
        onClose={() => setLockTarget(null)}
        onConfirm={() => setStatus.mutate({ id: lockTarget.id, status: lockTarget.status === 'LOCKED' ? 'ACTIVE' : 'LOCKED' })}
      />
    </>
  );
}
