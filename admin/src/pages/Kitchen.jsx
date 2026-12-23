import { useEffect, useMemo, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Alert, Box, Button, Card, CardActions, CardContent, Chip, MenuItem, Stack, TextField, Typography } from '@mui/material';
import VolumeUpIcon from '@mui/icons-material/VolumeUpOutlined';
import VolumeOffIcon from '@mui/icons-material/VolumeOffOutlined';
import QrCodeScannerIcon from '@mui/icons-material/QrCodeScanner';
import { get, post } from '../api/client.js';
import PageHeader from '../components/PageHeader.jsx';
import ConfirmDialog from '../components/ConfirmDialog.jsx';
import PickupScanDialog from '../components/PickupScanDialog.jsx';
import useApiMutation from '../components/useApiMutation.js';
import useOrderStream from '../realtime/useOrderStream.js';
import { chime, enableSound } from '../utils/beep.js';
import { dateTime, humanize, minutesSince } from '../utils/format.js';
import { KITCHEN_COLUMNS, kitchenActions } from '../utils/orderFlow.js';

const OUTLET_KEY = 'mori.kitchen.outlet';
const LATE_AFTER_MINUTES = 10;

export function OrderCard({ order, now, highlight, onAction, busy }) {
  const age = minutesSince(order.paidAt ?? order.createdAt, now);
  const late = age >= LATE_AFTER_MINUTES && ['PAID', 'ACCEPTED', 'PREPARING'].includes(order.status);
  return (
    <Card variant="outlined" sx={{ borderColor: late ? 'warning.main' : highlight ? 'primary.main' : 'divider', borderWidth: highlight || late ? 2 : 1 }}>
      <CardContent sx={{ pb: 1 }}>
        <Stack direction="row" justifyContent="space-between" alignItems="center">
          <Typography variant="h6" fontWeight={700}>
            {order.orderNumber}
          </Typography>
          <Chip size="small" label={humanize(order.type)} />
        </Stack>
        <Typography variant="caption" color={late ? 'warning.main' : 'text.secondary'}>
          {age} min ago{order.pickupTime ? ` · pickup ${dateTime(order.pickupTime)}` : ''}
        </Typography>
        <Stack spacing={0.75} sx={{ mt: 1.5 }}>
          {order.items.map((item, index) => (
            <Box key={index}>
              <Typography variant="body1" fontWeight={600}>
                {item.quantity} × {item.productName}
              </Typography>
              {(item.options ?? []).length > 0 && (
                <Typography variant="body2" color="text.secondary">
                  {item.options.map((o) => o.name).join(' · ')}
                </Typography>
              )}
              {item.note && (
                <Typography variant="body2" color="warning.main">
                  Note: {item.note}
                </Typography>
              )}
            </Box>
          ))}
        </Stack>
        {order.note && (
          <Alert severity="info" sx={{ mt: 1.5 }} icon={false}>
            {order.note}
          </Alert>
        )}
      </CardContent>
      <CardActions sx={{ px: 2, pb: 2, gap: 1, flexWrap: 'wrap' }}>
        {kitchenActions(order.status).map((action) => (
          <Button
            key={action.to}
            size="medium"
            variant={action.primary ? 'contained' : 'outlined'}
            color={action.danger ? 'error' : 'primary'}
            disabled={busy}
            onClick={() => onAction(order, action)}
          >
            {action.label}
          </Button>
        ))}
      </CardActions>
    </Card>
  );
}

export default function Kitchen() {
  const queryClient = useQueryClient();
  const [outletId, setOutletId] = useState(() => localStorage.getItem(OUTLET_KEY) ?? '');
  const [search, setSearch] = useState('');
  const [sound, setSound] = useState(false);
  const [now, setNow] = useState(() => Date.now());
  const [highlighted, setHighlighted] = useState({});
  const [cancelling, setCancelling] = useState(null);
  const [scanning, setScanning] = useState(false);

  const outlets = useQuery({ queryKey: ['kitchen-outlets'], queryFn: () => get('/kitchen/outlets') });

  useEffect(() => {
    const list = outlets.data;
    if (list?.length && !list.some((o) => o.id === outletId)) setOutletId(list[0].id);
  }, [outlets.data, outletId]);

  useEffect(() => {
    if (outletId) localStorage.setItem(OUTLET_KEY, outletId);
  }, [outletId]);

  useEffect(() => {
    const id = setInterval(() => setNow(Date.now()), 30000);
    return () => clearInterval(id);
  }, []);

  const ordersQuery = useQuery({
    queryKey: ['kitchen-orders', outletId],
    queryFn: () => get('/kitchen/orders', { outletId }),
    enabled: Boolean(outletId),
    refetchInterval: 30000, // safety net in case the WebSocket is down
  });

  const connection = useOrderStream(outletId, (event) => {
    queryClient.invalidateQueries({ queryKey: ['kitchen-orders', outletId] });
    if (event.status === 'PAID') {
      if (sound) chime();
      setHighlighted((h) => ({ ...h, [event.orderId]: true }));
    }
  });

  const transition = useApiMutation(({ id, status }) => post(`/kitchen/orders/${id}/status`, { status }), {
    invalidate: [['kitchen-orders']],
    onSuccess: () => setCancelling(null),
  });

  const onAction = (order, action) => {
    setHighlighted((h) => {
      const { [order.id]: _removed, ...rest } = h;
      return rest;
    });
    if (action.danger) setCancelling({ order, action });
    else transition.mutate({ id: order.id, status: action.to });
  };

  const orders = useMemo(() => {
    const term = search.trim().toLowerCase();
    const all = ordersQuery.data ?? [];
    return term ? all.filter((o) => o.orderNumber.toLowerCase().includes(term)) : all;
  }, [ordersQuery.data, search]);

  const toggleSound = () => {
    if (!sound && !enableSound()) return;
    setSound((s) => !s);
  };

  const noOutlets = outlets.isSuccess && (outlets.data ?? []).length === 0;

  return (
    <>
      <PageHeader
        title="Kitchen"
        subtitle="Live order queue"
        actions={
          <>
            <Chip size="small" color={connection === 'connected' ? 'success' : 'warning'} label={connection === 'connected' ? 'Live' : 'Reconnecting…'} sx={{ alignSelf: 'center' }} />
            <Button variant="contained" startIcon={<QrCodeScannerIcon />} onClick={() => setScanning(true)}>
              Scan pickup QR
            </Button>
            <Button variant={sound ? 'contained' : 'outlined'} startIcon={sound ? <VolumeUpIcon /> : <VolumeOffIcon />} onClick={toggleSound}>
              {sound ? 'Sound on' : 'Enable sound'}
            </Button>
          </>
        }
      />
      {noOutlets && <Alert severity="warning">You are not assigned to any outlet. Ask an administrator to assign you.</Alert>}
      {!noOutlets && (
        <>
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ mb: 2 }}>
            <TextField select size="small" label="Outlet" value={outletId} onChange={(e) => setOutletId(e.target.value)} sx={{ minWidth: 220 }}>
              {(outlets.data ?? []).map((o) => (
                <MenuItem key={o.id} value={o.id}>
                  {o.name}
                </MenuItem>
              ))}
            </TextField>
            <TextField size="small" label="Find order number" value={search} onChange={(e) => setSearch(e.target.value)} />
          </Stack>
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', md: 'repeat(2, 1fr)', xl: 'repeat(4, 1fr)' }, alignItems: 'start' }}>
            {KITCHEN_COLUMNS.map((column) => {
              const columnOrders = orders.filter((o) => o.status === column.status);
              return (
                <Box key={column.status} data-testid={`column-${column.status}`}>
                  <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 1 }}>
                    <Typography variant="subtitle1" fontWeight={700}>
                      {column.title}
                    </Typography>
                    <Chip size="small" label={columnOrders.length} />
                  </Stack>
                  <Stack spacing={1.5}>
                    {columnOrders.map((order) => (
                      <OrderCard key={order.id} order={order} now={now} highlight={Boolean(highlighted[order.id])} busy={transition.isPending} onAction={onAction} />
                    ))}
                    {columnOrders.length === 0 && (
                      <Typography variant="body2" color="text.secondary">
                        No orders
                      </Typography>
                    )}
                  </Stack>
                </Box>
              );
            })}
          </Box>
        </>
      )}
      <PickupScanDialog
        open={scanning}
        onClose={() => setScanning(false)}
        onCompleted={() => queryClient.invalidateQueries({ queryKey: ['kitchen-orders'] })}
      />
      <ConfirmDialog
        open={Boolean(cancelling)}
        title={cancelling?.action.label ?? ''}
        message={cancelling ? `Cancel order ${cancelling.order.orderNumber}? The customer will be notified and refunded.` : ''}
        confirmLabel="Yes, cancel order"
        danger
        busy={transition.isPending}
        onClose={() => setCancelling(null)}
        onConfirm={() => transition.mutate({ id: cancelling.order.id, status: cancelling.action.to })}
      />
    </>
  );
}
