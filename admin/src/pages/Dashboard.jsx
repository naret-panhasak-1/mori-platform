import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Box, Card, CardContent, MenuItem, Paper, Stack, TextField, Typography } from '@mui/material';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { get } from '../api/client.js';
import PageHeader from '../components/PageHeader.jsx';
import DataTable from '../components/DataTable.jsx';
import StatusChip from '../components/StatusChip.jsx';
import { money } from '../utils/format.js';

function Kpi({ label, value, hint }) {
  return (
    <Card variant="outlined">
      <CardContent>
        <Typography variant="body2" color="text.secondary">
          {label}
        </Typography>
        <Typography variant="h5" fontWeight={700}>
          {value}
        </Typography>
        {hint && (
          <Typography variant="caption" color="text.secondary">
            {hint}
          </Typography>
        )}
      </CardContent>
    </Card>
  );
}

export default function Dashboard() {
  const [days, setDays] = useState(7);
  const [outletId, setOutletId] = useState('');
  const outlets = useQuery({ queryKey: ['outlets'], queryFn: () => get('/admin/outlets') });
  const { data, isLoading, isError } = useQuery({
    queryKey: ['dashboard', days, outletId],
    queryFn: () => get('/admin/dashboard', { days, outletId }),
    refetchInterval: 60000,
  });

  const chart = (data?.salesByDay ?? []).map((d) => ({ day: d.day.slice(5), sales: Number(d.sales), orders: d.orders }));
  const statusEntries = Object.entries(data?.ordersByStatus ?? {});

  return (
    <>
      <PageHeader
        title="Dashboard"
        subtitle="Sales and activity for the selected period"
        actions={
          <>
            <TextField select size="small" label="Outlet" value={outletId} onChange={(e) => setOutletId(e.target.value)} sx={{ minWidth: 180 }}>
              <MenuItem value="">All outlets</MenuItem>
              {(outlets.data ?? []).map((o) => (
                <MenuItem key={o.id} value={o.id}>
                  {o.name}
                </MenuItem>
              ))}
            </TextField>
            <TextField select size="small" label="Period" value={days} onChange={(e) => setDays(Number(e.target.value))} sx={{ minWidth: 130 }}>
              {[1, 7, 30, 90].map((d) => (
                <MenuItem key={d} value={d}>
                  {d === 1 ? 'Last 24 hours' : `Last ${d} days`}
                </MenuItem>
              ))}
            </TextField>
          </>
        }
      />
      {isError && <Typography color="error">Could not load the dashboard.</Typography>}
      {isLoading && <Typography color="text.secondary">Loading…</Typography>}
      {data && (
        <Stack spacing={3}>
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr 1fr', md: 'repeat(4, 1fr)' } }}>
            <Kpi label="Total sales" value={money(data.totalSales)} hint={`${data.paidOrders} paid orders`} />
            <Kpi label="Active orders" value={data.activeOrders} hint="Paid, not yet completed" />
            <Kpi label="Cancelled" value={data.cancelledOrders} hint="In the period" />
            <Kpi label="Customers" value={data.totalCustomers} hint={`${data.newCustomers} new in the period`} />
          </Box>

          <Paper variant="outlined" sx={{ p: 2 }}>
            <Typography variant="subtitle1" fontWeight={600} sx={{ mb: 1 }}>
              Sales by day
            </Typography>
            {chart.length === 0 ? (
              <Typography color="text.secondary">No paid orders in this period.</Typography>
            ) : (
              <Box sx={{ height: 280 }}>
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={chart}>
                    <CartesianGrid strokeDasharray="3 3" vertical={false} />
                    <XAxis dataKey="day" />
                    <YAxis />
                    <Tooltip formatter={(value, name) => (name === 'sales' ? money(value) : value)} />
                    <Bar dataKey="sales" fill="#7a4e2d" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </Box>
            )}
          </Paper>

          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', lg: '1fr 1fr' } }}>
            <Box>
              <Typography variant="subtitle1" fontWeight={600} sx={{ mb: 1 }}>
                Top products
              </Typography>
              <DataTable
                rows={data.topProducts.map((p, i) => ({ ...p, id: i }))}
                columns={[
                  { key: 'name', label: 'Product' },
                  { key: 'quantity', label: 'Sold', align: 'right' },
                  { key: 'amount', label: 'Sales', align: 'right', render: (r) => money(r.amount) },
                ]}
              />
            </Box>
            <Box>
              <Typography variant="subtitle1" fontWeight={600} sx={{ mb: 1 }}>
                Sales by outlet
              </Typography>
              <DataTable
                rows={data.salesByOutlet.map((p, i) => ({ ...p, id: i }))}
                columns={[
                  { key: 'name', label: 'Outlet' },
                  { key: 'quantity', label: 'Orders', align: 'right' },
                  { key: 'amount', label: 'Sales', align: 'right', render: (r) => money(r.amount) },
                ]}
              />
            </Box>
          </Box>

          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', lg: '1fr 1fr' } }}>
            <Paper variant="outlined" sx={{ p: 2 }}>
              <Typography variant="subtitle1" fontWeight={600} sx={{ mb: 1 }}>
                Orders by status
              </Typography>
              <Stack direction="row" spacing={1} flexWrap="wrap" useFlexGap>
                {statusEntries.length === 0 && <Typography color="text.secondary">No orders</Typography>}
                {statusEntries.map(([status, count]) => (
                  <Stack key={status} direction="row" spacing={0.5} alignItems="center">
                    <StatusChip status={status} />
                    <Typography variant="body2">{count}</Typography>
                  </Stack>
                ))}
              </Stack>
            </Paper>
            <Paper variant="outlined" sx={{ p: 2 }}>
              <Typography variant="subtitle1" fontWeight={600} sx={{ mb: 1 }}>
                Loyalty activity
              </Typography>
              <Box sx={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 1 }}>
                <Typography variant="body2">Points issued: {data.loyalty.pointsIssued}</Typography>
                <Typography variant="body2">Points redeemed: {data.loyalty.pointsRedeemed}</Typography>
                <Typography variant="body2">Bubbles issued: {data.loyalty.bubblesIssued}</Typography>
                <Typography variant="body2">Bubbles redeemed: {data.loyalty.bubblesRedeemed}</Typography>
              </Box>
            </Paper>
          </Box>
        </Stack>
      )}
    </>
  );
}
