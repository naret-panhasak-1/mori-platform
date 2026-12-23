import { useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import {
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  MenuItem,
  Stack,
  Tab,
  Tabs,
  TextField,
  Typography,
} from '@mui/material';
import { get, post } from '../api/client.js';
import PageHeader from '../components/PageHeader.jsx';
import DataTable from '../components/DataTable.jsx';
import StatusChip from '../components/StatusChip.jsx';
import ReasonDialog from '../components/ReasonDialog.jsx';
import ConfirmDialog from '../components/ConfirmDialog.jsx';
import useApiMutation from '../components/useApiMutation.js';
import useDebounced from '../utils/useDebounced.js';
import { dateTime, humanize, money, toIsoOrNull } from '../utils/format.js';
import { ORDER_STATUSES, adminNextStatuses, canRefund } from '../utils/orderFlow.js';

function OrderDetail({ orderId, onClose }) {
  const [refunding, setRefunding] = useState(false);
  const [pendingStatus, setPendingStatus] = useState(null);
  const { data } = useQuery({ queryKey: ['order', orderId], queryFn: () => get(`/admin/orders/${orderId}`), enabled: Boolean(orderId) });
  const invalidate = [['order', orderId], ['orders'], ['dashboard'], ['payments']];

  const changeStatus = useApiMutation((status) => post(`/admin/orders/${orderId}/status`, { status }), {
    invalidate,
    success: 'Order updated',
    onSuccess: () => setPendingStatus(null),
  });
  const refund = useApiMutation((reason) => post(`/admin/orders/${orderId}/refund`, { reason }), {
    invalidate,
    success: 'Order refunded',
    onSuccess: () => setRefunding(false),
  });

  const order = data?.order;
  return (
    <Dialog open={Boolean(orderId)} onClose={onClose} fullWidth maxWidth="md">
      <DialogTitle>
        {order ? (
          <Stack direction="row" spacing={1.5} alignItems="center">
            <span>Order {order.orderNumber}</span>
            <StatusChip status={order.status} />
          </Stack>
        ) : (
          'Order'
        )}
      </DialogTitle>
      <DialogContent dividers>
        {!order && <Typography color="text.secondary">Loading…</Typography>}
        {order && (
          <Stack spacing={2}>
            <Box sx={{ display: 'grid', gap: 1, gridTemplateColumns: { xs: '1fr', sm: '1fr 1fr' } }}>
              <Typography variant="body2">Customer: {data.customerName ?? '—'} {data.customerPhone ? `(${data.customerPhone})` : ''}</Typography>
              <Typography variant="body2">Outlet: {order.outletName}</Typography>
              <Typography variant="body2">Type: {humanize(order.type)}</Typography>
              <Typography variant="body2">Pickup: {order.pickupTime ? dateTime(order.pickupTime) : '—'}</Typography>
              <Typography variant="body2">Created: {dateTime(order.createdAt)}</Typography>
              <Typography variant="body2">Paid: {order.paidAt ? dateTime(order.paidAt) : '—'}</Typography>
            </Box>
            {order.note && <Typography variant="body2">Note: {order.note}</Typography>}
            <Divider />
            <DataTable
              rows={order.items.map((i, index) => ({ ...i, id: index }))}
              columns={[
                {
                  key: 'productName',
                  label: 'Item',
                  render: (i) => (
                    <>
                      <Typography variant="body2">{i.productName}</Typography>
                      <Typography variant="caption" color="text.secondary">
                        {(i.options ?? []).map((o) => o.name).join(', ')}
                      </Typography>
                    </>
                  ),
                },
                { key: 'quantity', label: 'Qty', align: 'right' },
                { key: 'unitPrice', label: 'Unit', align: 'right', render: (i) => money(i.unitPrice, order.currency) },
                { key: 'lineTotal', label: 'Total', align: 'right', render: (i) => money(i.lineTotal, order.currency) },
              ]}
            />
            <Box sx={{ ml: 'auto', textAlign: 'right' }}>
              <Typography variant="body2">Subtotal {money(order.subtotal, order.currency)}</Typography>
              <Typography variant="body2">Discounts −{money(order.discountTotal, order.currency)}</Typography>
              <Typography variant="body2">Points −{money(order.pointsDiscount, order.currency)}</Typography>
              <Typography fontWeight={700}>Total {money(order.total, order.currency)}</Typography>
            </Box>
            <Divider />
            <Typography variant="subtitle2">Payments</Typography>
            <DataTable
              rows={data.payments}
              empty="No payment attempts"
              columns={[
                { key: 'provider', label: 'Provider' },
                { key: 'method', label: 'Method', render: (p) => humanize(p.method) },
                { key: 'status', label: 'Status', render: (p) => <StatusChip status={p.status} /> },
                { key: 'amount', label: 'Amount', align: 'right', render: (p) => money(p.amount, p.currency) },
                { key: 'failureReason', label: 'Note' },
              ]}
            />
            <Typography variant="subtitle2">Timeline</Typography>
            <Stack spacing={0.5}>
              {order.timeline.map((t, i) => (
                <Typography key={i} variant="body2">
                  {dateTime(t.at)} — {humanize(t.status)}
                </Typography>
              ))}
            </Stack>
          </Stack>
        )}
      </DialogContent>
      <DialogActions sx={{ flexWrap: 'wrap', gap: 1 }}>
        {order &&
          adminNextStatuses(order.status).map((status) => (
            <Button key={status} variant={status === 'CANCELLED' ? 'outlined' : 'contained'} color={status === 'CANCELLED' ? 'error' : 'primary'} onClick={() => setPendingStatus(status)}>
              {status === 'CANCELLED' ? 'Cancel order' : `Mark ${humanize(status).toLowerCase()}`}
            </Button>
          ))}
        {order && canRefund(order.status) && (
          <Button color="error" onClick={() => setRefunding(true)}>
            Refund
          </Button>
        )}
        <Box sx={{ flexGrow: 1 }} />
        <Button onClick={onClose}>Close</Button>
      </DialogActions>
      <ConfirmDialog
        open={Boolean(pendingStatus)}
        title="Change order status"
        message={`Set this order to ${humanize(pendingStatus)}?`}
        danger={pendingStatus === 'CANCELLED'}
        busy={changeStatus.isPending}
        onClose={() => setPendingStatus(null)}
        onConfirm={() => changeStatus.mutate(pendingStatus)}
      />
      <ReasonDialog
        open={refunding}
        title="Refund order"
        message="Card payments return to the customer's card automatically. Gateway payments are queued for a manual refund."
        confirmLabel="Refund"
        danger
        busy={refund.isPending}
        onClose={() => setRefunding(false)}
        onConfirm={(reason) => refund.mutate(reason)}
      />
    </Dialog>
  );
}

function OrdersTab() {
  const [filters, setFilters] = useState({ status: '', type: '', q: '', from: '', to: '' });
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [selected, setSelected] = useState(null);
  const q = useDebounced(filters.q);
  const params = { status: filters.status, type: filters.type, q, from: toIsoOrNull(filters.from), to: toIsoOrNull(filters.to), page, size };
  const { data, isFetching } = useQuery({ queryKey: ['orders', params], queryFn: () => get('/admin/orders', params), placeholderData: keepPreviousData, refetchInterval: 30000 });

  const set = (key) => (e) => {
    setFilters((f) => ({ ...f, [key]: e.target.value }));
    setPage(0);
  };

  return (
    <>
      <Stack direction={{ xs: 'column', md: 'row' }} spacing={1} sx={{ mb: 2 }}>
        <TextField size="small" label="Order number" value={filters.q} onChange={set('q')} />
        <TextField select size="small" label="Status" value={filters.status} onChange={set('status')} sx={{ minWidth: 170 }}>
          <MenuItem value="">All</MenuItem>
          {ORDER_STATUSES.map((s) => (
            <MenuItem key={s} value={s}>
              {humanize(s)}
            </MenuItem>
          ))}
        </TextField>
        <TextField select size="small" label="Type" value={filters.type} onChange={set('type')} sx={{ minWidth: 140 }}>
          <MenuItem value="">All</MenuItem>
          <MenuItem value="PICKUP">Pickup</MenuItem>
          <MenuItem value="SELF_ORDER">Self order</MenuItem>
        </TextField>
        <TextField size="small" type="datetime-local" label="From" value={filters.from} onChange={set('from')} slotProps={{ inputLabel: { shrink: true } }} />
        <TextField size="small" type="datetime-local" label="To" value={filters.to} onChange={set('to')} slotProps={{ inputLabel: { shrink: true } }} />
      </Stack>
      <DataTable
        loading={isFetching}
        rows={data?.items ?? []}
        page={page}
        size={size}
        total={data?.total}
        onPage={setPage}
        onSize={(n) => {
          setSize(n);
          setPage(0);
        }}
        onRowClick={(row) => setSelected(row.id)}
        columns={[
          { key: 'orderNumber', label: 'Order' },
          { key: 'createdAt', label: 'Created', render: (r) => dateTime(r.createdAt) },
          { key: 'customer', label: 'Customer', render: (r) => r.customerName ?? r.customerPhone ?? '—' },
          { key: 'outletName', label: 'Outlet' },
          { key: 'type', label: 'Type', render: (r) => humanize(r.type) },
          { key: 'status', label: 'Status', render: (r) => <StatusChip status={r.status} /> },
          { key: 'total', label: 'Total', align: 'right', render: (r) => money(r.total, r.currency) },
        ]}
      />
      <OrderDetail orderId={selected} onClose={() => setSelected(null)} />
    </>
  );
}

function RefundQueueTab() {
  const [page, setPage] = useState(0);
  const { data, isFetching } = useQuery({
    queryKey: ['payments', 'REFUND_REQUIRED', page],
    queryFn: () => get('/admin/payments', { status: 'REFUND_REQUIRED', page, size: 20 }),
    placeholderData: keepPreviousData,
  });
  const [confirming, setConfirming] = useState(null);
  const markRefunded = useApiMutation((id) => post(`/admin/payments/${id}/mark-refunded`), {
    invalidate: [['payments']],
    success: 'Marked as refunded',
    onSuccess: () => setConfirming(null),
  });

  return (
    <>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        Gateway payments for cancelled or refunded orders. Return the money through your payment gateway, then confirm here.
      </Typography>
      <DataTable
        loading={isFetching}
        rows={data?.items ?? []}
        page={page}
        size={20}
        total={data?.total}
        onPage={setPage}
        onSize={() => {}}
        empty="No payments are waiting for a refund"
        columns={[
          { key: 'createdAt', label: 'Created', render: (p) => dateTime(p.createdAt) },
          { key: 'provider', label: 'Provider' },
          { key: 'providerRef', label: 'Reference' },
          { key: 'amount', label: 'Amount', align: 'right', render: (p) => money(p.amount, p.currency) },
          { key: 'failureReason', label: 'Note' },
          {
            key: 'action',
            label: '',
            align: 'right',
            render: (p) => (
              <Button size="small" variant="outlined" onClick={() => setConfirming(p)}>
                Mark refunded
              </Button>
            ),
          },
        ]}
      />
      <ConfirmDialog
        open={Boolean(confirming)}
        title="Confirm refund"
        message={confirming ? `Confirm that ${money(confirming.amount, confirming.currency)} was returned to the customer through the gateway?` : ''}
        busy={markRefunded.isPending}
        onClose={() => setConfirming(null)}
        onConfirm={() => markRefunded.mutate(confirming.id)}
      />
    </>
  );
}

export default function Orders() {
  const [tab, setTab] = useState(0);
  return (
    <>
      <PageHeader title="Orders" subtitle="Search, update and refund orders" />
      <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 2 }}>
        <Tab label="Orders" />
        <Tab label="Refund queue" />
      </Tabs>
      {tab === 0 ? <OrdersTab /> : <RefundQueueTab />}
    </>
  );
}
