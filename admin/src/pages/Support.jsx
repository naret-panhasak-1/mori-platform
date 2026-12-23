import { useEffect, useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, MenuItem, Paper, Stack, Tab, Tabs, TextField, Typography } from '@mui/material';
import { z } from 'zod';
import { del, get, post, put } from '../api/client.js';
import PageHeader from '../components/PageHeader.jsx';
import DataTable from '../components/DataTable.jsx';
import StatusChip from '../components/StatusChip.jsx';
import FormDialog from '../components/FormDialog.jsx';
import ConfirmDialog from '../components/ConfirmDialog.jsx';
import useApiMutation from '../components/useApiMutation.js';
import useZodForm from '../components/useZodForm.js';
import { SwitchInput, TextInput } from '../components/fields.jsx';
import { dateTime, humanize } from '../utils/format.js';

const STATUSES = ['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'];
const CATEGORIES = ['ORDER', 'PAYMENT', 'MEMBERSHIP', 'MISSING_POINTS', 'LOST_CARD', 'FEEDBACK', 'OTHER'];

// ------------------------------------------------------------------ requests
function TicketDialog({ ticketId, onClose }) {
  const [reply, setReply] = useState('');
  const { data: ticket } = useQuery({ queryKey: ['support-ticket', ticketId], queryFn: () => get(`/admin/support/tickets/${ticketId}`), enabled: Boolean(ticketId), refetchInterval: 20000 });
  useEffect(() => setReply(''), [ticketId]);
  const send = useApiMutation((body) => post(`/admin/support/tickets/${ticketId}/messages`, { body }), {
    invalidate: [['support-ticket', ticketId], ['support-tickets']],
    success: 'Reply sent',
    onSuccess: () => setReply(''),
  });
  const setStatus = useApiMutation((status) => post(`/admin/support/tickets/${ticketId}/status`, { status }), {
    invalidate: [['support-ticket', ticketId], ['support-tickets']],
    success: 'Status updated',
  });
  const closed = ticket?.status === 'CLOSED';
  return (
    <Dialog open={Boolean(ticketId)} onClose={onClose} fullWidth maxWidth="md">
      <DialogTitle>
        {ticket ? `${ticket.ticketNumber} · ${ticket.subject}` : 'Request'}
      </DialogTitle>
      <DialogContent dividers>
        {ticket && (
          <Stack spacing={2}>
            <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap>
              <StatusChip status={ticket.status} />
              <Chip size="small" variant="outlined" label={humanize(ticket.category)} />
              <Typography variant="body2" color="text.secondary">
                {ticket.customerName} {ticket.customerPhone ? `· ${ticket.customerPhone}` : ''}{ticket.orderNumber ? ` · Order ${ticket.orderNumber}` : ''}
              </Typography>
              <Box sx={{ flexGrow: 1 }} />
              <TextField select size="small" label="Status" value={ticket.status} onChange={(e) => setStatus.mutate(e.target.value)} sx={{ minWidth: 160 }}>
                {STATUSES.map((s) => <MenuItem key={s} value={s}>{humanize(s)}</MenuItem>)}
              </TextField>
            </Stack>
            <Stack spacing={1}>
              {ticket.messages.map((m) => (
                <Paper key={m.id} variant="outlined" sx={{ p: 1.5, alignSelf: m.authorType === 'STAFF' ? 'flex-end' : 'flex-start', maxWidth: '85%', bgcolor: m.authorType === 'STAFF' ? 'action.hover' : 'background.paper' }}>
                  <Typography variant="caption" color="text.secondary">{m.authorType === 'STAFF' ? 'MORI team' : 'Customer'} · {dateTime(m.createdAt)}</Typography>
                  <Typography variant="body2" sx={{ whiteSpace: 'pre-wrap' }}>{m.body}</Typography>
                </Paper>
              ))}
            </Stack>
            {closed ? (
              <Typography variant="body2" color="text.secondary">This request is closed. Change its status to reply again.</Typography>
            ) : (
              <TextField label="Reply" value={reply} onChange={(e) => setReply(e.target.value)} multiline minRows={3} size="small" fullWidth slotProps={{ htmlInput: { maxLength: 2000 } }} helperText="The customer sees your reply in the app and gets a notification." />
            )}
          </Stack>
        )}
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Close</Button>
        {!closed && <Button variant="contained" disabled={send.isPending || reply.trim() === ''} onClick={() => send.mutate(reply.trim())}>Send reply</Button>}
      </DialogActions>
    </Dialog>
  );
}

function RequestsTab() {
  const [status, setStatus] = useState('');
  const [category, setCategory] = useState('');
  const [q, setQ] = useState('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [openId, setOpenId] = useState(null);
  const params = { status, category, q, page, size };
  const { data, isFetching } = useQuery({ queryKey: ['support-tickets', params], queryFn: () => get('/admin/support/tickets', params), placeholderData: keepPreviousData, refetchInterval: 30000 });
  return (
    <>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ mb: 2 }}>
        <TextField size="small" label="Search" value={q} onChange={(e) => { setQ(e.target.value); setPage(0); }} placeholder="Ticket, subject, customer" sx={{ minWidth: 240 }} />
        <TextField select size="small" label="Status" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }} sx={{ minWidth: 160 }}>
          <MenuItem value=""><em>All</em></MenuItem>
          {STATUSES.map((s) => <MenuItem key={s} value={s}>{humanize(s)}</MenuItem>)}
        </TextField>
        <TextField select size="small" label="Category" value={category} onChange={(e) => { setCategory(e.target.value); setPage(0); }} sx={{ minWidth: 180 }}>
          <MenuItem value=""><em>All</em></MenuItem>
          {CATEGORIES.map((c) => <MenuItem key={c} value={c}>{humanize(c)}</MenuItem>)}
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
        onRowClick={(t) => setOpenId(t.id)}
        empty="No requests"
        columns={[
          { key: 'ticketNumber', label: 'Request', render: (t) => <><Typography variant="body2" fontWeight={600}>{t.ticketNumber}</Typography><Typography variant="caption" color="text.secondary">{t.subject}</Typography></> },
          { key: 'category', label: 'Category', render: (t) => humanize(t.category) },
          { key: 'customer', label: 'Customer', render: (t) => <>{t.customerName}<Typography variant="caption" color="text.secondary" display="block">{t.customerPhone}</Typography></> },
          { key: 'status', label: 'Status', render: (t) => <StatusChip status={t.status} /> },
          { key: 'updatedAt', label: 'Last activity', render: (t) => dateTime(t.updatedAt) },
        ]}
      />
      <TicketDialog ticketId={openId} onClose={() => setOpenId(null)} />
    </>
  );
}

// ------------------------------------------------------------------ FAQ
const faqSchema = z.object({
  question: z.string().trim().min(1, 'Question is required').max(300),
  answer: z.string().trim().min(1, 'Answer is required').max(3000),
  sortOrder: z.coerce.number({ invalid_type_error: 'Enter a number' }).int('Whole number'),
  active: z.boolean(),
});

function FaqDialog({ open, item, onClose }) {
  const form = useZodForm(faqSchema, {});
  useEffect(() => {
    if (open) form.reset(item ? { question: item.question, answer: item.answer, sortOrder: item.sortOrder, active: item.active } : { question: '', answer: '', sortOrder: 0, active: true });
  }, [open, item, form]);
  const save = useApiMutation((v) => (item ? put(`/admin/support/faq/${item.id}`, v) : post('/admin/support/faq', v)), { invalidate: [['faq']], success: 'FAQ saved', onSuccess: onClose });
  return (
    <FormDialog open={open} title={item ? 'Edit FAQ' : 'New FAQ'} onClose={onClose} submitting={save.isPending} onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <TextInput control={form.control} name="question" label="Question" />
      <TextInput control={form.control} name="answer" label="Answer" multiline minRows={4} />
      <TextInput control={form.control} name="sortOrder" label="Order (lowest first)" type="number" />
      <SwitchInput control={form.control} name="active" label="Shown in the app" />
    </FormDialog>
  );
}

function FaqTab() {
  const [editing, setEditing] = useState(null);
  const [open, setOpen] = useState(false);
  const [removing, setRemoving] = useState(null);
  const { data, isFetching } = useQuery({ queryKey: ['faq'], queryFn: () => get('/admin/support/faq') });
  const remove = useApiMutation((id) => del(`/admin/support/faq/${id}`), { invalidate: [['faq']], success: 'FAQ deleted', onSuccess: () => setRemoving(null) });
  const edit = (item) => {
    setEditing(item);
    setOpen(true);
  };
  return (
    <>
      <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ mb: 1 }}>
        <Typography variant="body2" color="text.secondary">Answers customers see on the Help screen of the app.</Typography>
        <Button variant="contained" onClick={() => edit(null)}>New FAQ</Button>
      </Stack>
      <DataTable
        loading={isFetching}
        rows={data ?? []}
        empty="No FAQ yet"
        columns={[
          { key: 'question', label: 'Question', render: (f) => <><Typography variant="body2" fontWeight={600}>{f.question}</Typography><Typography variant="caption" color="text.secondary">{f.answer.length > 120 ? `${f.answer.slice(0, 117)}...` : f.answer}</Typography></> },
          { key: 'sortOrder', label: 'Order', align: 'right' },
          { key: 'active', label: 'Status', render: (f) => <StatusChip status={f.active ? 'ACTIVE' : 'INACTIVE'} /> },
          { key: 'actions', label: '', align: 'right', render: (f) => <><Button size="small" onClick={() => edit(f)}>Edit</Button><Button size="small" color="error" onClick={() => setRemoving(f)}>Delete</Button></> },
        ]}
      />
      <FaqDialog open={open} item={editing} onClose={() => setOpen(false)} />
      <ConfirmDialog open={Boolean(removing)} title="Delete FAQ" message={`Delete "${removing?.question ?? ''}"?`} confirmLabel="Delete" danger busy={remove.isPending} onClose={() => setRemoving(null)} onConfirm={() => remove.mutate(removing.id)} />
    </>
  );
}

// ------------------------------------------------------------------ contact details
const contactSchema = z.object({
  phone: z.string().max(40),
  email: z.string().max(120).refine((v) => v === '' || /^\S+@\S+\.\S+$/.test(v), 'Enter a valid email'),
  hours: z.string().max(200),
});

function ContactTab() {
  const { data } = useQuery({ queryKey: ['support-contact'], queryFn: () => get('/admin/support/contact') });
  const form = useZodForm(contactSchema, { phone: '', email: '', hours: '' });
  useEffect(() => {
    if (data) form.reset({ phone: data.phone ?? '', email: data.email ?? '', hours: data.hours ?? '' });
  }, [data, form]);
  const save = useApiMutation((v) => put('/admin/support/contact', v), { invalidate: [['support-contact']], success: 'Contact details saved' });
  return (
    <Paper variant="outlined" sx={{ p: 2, maxWidth: 560 }}>
      <form onSubmit={form.handleSubmit((v) => save.mutate(v))} noValidate>
        <Stack spacing={2}>
          <Typography variant="body2" color="text.secondary">Shown on the Help screen so customers know how to reach you.</Typography>
          <TextInput control={form.control} name="phone" label="Phone" />
          <TextInput control={form.control} name="email" label="Email" />
          <TextInput control={form.control} name="hours" label="Opening hours" />
          <Box><Button type="submit" variant="contained" disabled={save.isPending}>Save contact details</Button></Box>
        </Stack>
      </form>
    </Paper>
  );
}

export default function Support() {
  const [tab, setTab] = useState(0);
  return (
    <>
      <PageHeader title="Support" subtitle="Customer requests, help content and contact details" />
      <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 2 }}>
        <Tab label="Requests" />
        <Tab label="FAQ" />
        <Tab label="Contact details" />
      </Tabs>
      {tab === 0 && <RequestsTab />}
      {tab === 1 && <FaqTab />}
      {tab === 2 && <ContactTab />}
    </>
  );
}
