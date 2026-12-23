import { useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, Stack, TextField, Typography } from '@mui/material';
import { get } from '../api/client.js';
import PageHeader from '../components/PageHeader.jsx';
import DataTable from '../components/DataTable.jsx';
import useDebounced from '../utils/useDebounced.js';
import { dateTime } from '../utils/format.js';

const ENTITY_TYPES = ['Order', 'Payment', 'Product', 'Category', 'Outlet', 'Promotion', 'Reward', 'Banner', 'User', 'MembershipCard', 'Campaign', 'LoyaltyRules'];

function JsonBlock({ title, value }) {
  return (
    <Box sx={{ flex: 1, minWidth: 0 }}>
      <Typography variant="subtitle2" sx={{ mb: 0.5 }}>{title}</Typography>
      <Box component="pre" sx={{ m: 0, p: 1.5, bgcolor: 'action.hover', borderRadius: 1, fontSize: 12, overflow: 'auto', maxHeight: 360 }}>
        {value ? JSON.stringify(value, null, 2) : '—'}
      </Box>
    </Box>
  );
}

export default function Audit() {
  const [entityType, setEntityType] = useState('');
  const [entityId, setEntityId] = useState('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(50);
  const [selected, setSelected] = useState(null);
  const id = useDebounced(entityId);
  const params = { entityType, entityId: id, page, size };
  const { data, isFetching } = useQuery({ queryKey: ['audit', params], queryFn: () => get('/admin/audit-logs', params), placeholderData: keepPreviousData });
  return (
    <>
      <PageHeader title="Audit log" subtitle="Every sensitive admin action: who, what, when, before and after. Entries cannot be edited or deleted." />
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ mb: 2 }}>
        <TextField select size="small" label="Entity type" value={entityType} onChange={(e) => { setEntityType(e.target.value); setPage(0); }} sx={{ minWidth: 180 }} slotProps={{ select: { native: true }, inputLabel: { shrink: true } }}>
          <option value="">All</option>
          {ENTITY_TYPES.map((t) => (
            <option key={t} value={t}>{t}</option>
          ))}
        </TextField>
        <TextField size="small" label="Entity id" value={entityId} onChange={(e) => { setEntityId(e.target.value); setPage(0); }} sx={{ minWidth: 300 }} />
      </Stack>
      <DataTable
        loading={isFetching}
        rows={data?.items ?? []}
        page={page}
        size={size}
        total={data?.total}
        onPage={setPage}
        onSize={(n) => { setSize(n); setPage(0); }}
        onRowClick={setSelected}
        columns={[
          { key: 'createdAt', label: 'When', render: (a) => dateTime(a.createdAt) },
          { key: 'action', label: 'Action', render: (a) => <code>{a.action}</code> },
          { key: 'entityType', label: 'Entity' },
          { key: 'entityId', label: 'Id', render: (a) => <Typography variant="caption">{a.entityId}</Typography> },
          { key: 'actorId', label: 'Actor', render: (a) => <Typography variant="caption">{a.actorId}</Typography> },
          { key: 'ipAddress', label: 'IP' },
        ]}
      />
      <Dialog open={Boolean(selected)} onClose={() => setSelected(null)} fullWidth maxWidth="lg">
        <DialogTitle>{selected?.action}</DialogTitle>
        <DialogContent dividers>
          <Typography variant="body2" sx={{ mb: 2 }}>
            {selected && `${selected.entityType} ${selected.entityId} · ${dateTime(selected.createdAt)} · by ${selected.actorId ?? 'system'} · ${selected.ipAddress ?? 'unknown IP'}`}
          </Typography>
          <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
            <JsonBlock title="Before" value={selected?.before} />
            <JsonBlock title="After" value={selected?.after} />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setSelected(null)}>Close</Button>
        </DialogActions>
      </Dialog>
    </>
  );
}
