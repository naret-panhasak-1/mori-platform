import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Alert, Box, Button, CircularProgress, MenuItem, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography } from '@mui/material';
import { download, get } from '../api/client.js';
import PageHeader from '../components/PageHeader.jsx';
import { useNotify } from '../components/Notify.jsx';
import { errorMessage } from '../utils/format.js';
import { GRANULARITIES, REPORTS, defaultRange, formatCell } from '../utils/reports.js';

function ReportTableView({ report }) {
  const numeric = (type) => type !== 'text' && type !== 'date';
  return (
    <TableContainer component={Paper} variant="outlined">
      <Table size="small">
        <TableHead>
          <TableRow>
            {report.columns.map((c) => (
              <TableCell key={c.key} align={numeric(c.type) ? 'right' : 'left'} sx={{ fontWeight: 600 }}>{c.label}</TableCell>
            ))}
          </TableRow>
        </TableHead>
        <TableBody>
          {report.rows.map((row, i) => (
            <TableRow key={i} hover>
              {report.columns.map((c, j) => (
                <TableCell key={c.key} align={numeric(c.type) ? 'right' : 'left'}>{formatCell(row[j], c.type, report.granularity)}</TableCell>
              ))}
            </TableRow>
          ))}
          {report.rows.length === 0 && (
            <TableRow>
              <TableCell colSpan={report.columns.length}>
                <Typography color="text.secondary" sx={{ py: 3, textAlign: 'center' }}>No data for this period</Typography>
              </TableCell>
            </TableRow>
          )}
          {report.totals && report.rows.length > 0 && (
            <TableRow sx={{ '& td': { fontWeight: 700, borderTop: 2, borderColor: 'divider' } }}>
              {report.columns.map((c, j) => (
                <TableCell key={c.key} align={numeric(c.type) ? 'right' : 'left'}>{j === 0 ? report.totals[0] : formatCell(report.totals[j], c.type, report.granularity)}</TableCell>
              ))}
            </TableRow>
          )}
        </TableBody>
      </Table>
    </TableContainer>
  );
}

export default function Reports() {
  const notify = useNotify();
  const initial = defaultRange();
  const [key, setKey] = useState('sales');
  const [from, setFrom] = useState(initial.from);
  const [to, setTo] = useState(initial.to);
  const [granularity, setGranularity] = useState('DAY');
  const [outletId, setOutletId] = useState('');
  const [exporting, setExporting] = useState(false);
  const definition = REPORTS.find((r) => r.key === key);
  const params = { from, to, granularity: definition.period ? granularity : '', outletId: definition.outlet ? outletId : '' };
  const outlets = useQuery({ queryKey: ['outlets'], queryFn: () => get('/admin/outlets') });
  const { data: report, isFetching, error } = useQuery({ queryKey: ['report', key, params], queryFn: () => get(`/admin/reports/${key}`, params), enabled: Boolean(from && to) });

  const exportAs = async (format) => {
    setExporting(true);
    try {
      await download(`/admin/reports/${key}/export`, { ...params, format }, `mori-${key}.${format}`);
    } catch (e) {
      notify.error(await exportError(e));
    } finally {
      setExporting(false);
    }
  };

  return (
    <>
      <PageHeader
        title="Reports"
        subtitle="Sales, orders, customers, loyalty and promotions. Dates use Cambodia time."
        actions={
          <>
            <Button variant="outlined" disabled={exporting || !report} onClick={() => exportAs('csv')}>Export CSV</Button>
            <Button variant="outlined" disabled={exporting || !report} onClick={() => exportAs('xlsx')}>Export Excel</Button>
          </>
        }
      />
      <Stack direction={{ xs: 'column', md: 'row' }} spacing={1} sx={{ mb: 2 }} useFlexGap flexWrap="wrap">
        <TextField select size="small" label="Report" value={key} onChange={(e) => setKey(e.target.value)} sx={{ minWidth: 280 }}>
          {REPORTS.map((r) => <MenuItem key={r.key} value={r.key}>{r.label}</MenuItem>)}
        </TextField>
        <TextField size="small" label="From" type="date" value={from} onChange={(e) => setFrom(e.target.value)} slotProps={{ inputLabel: { shrink: true } }} />
        <TextField size="small" label="To" type="date" value={to} onChange={(e) => setTo(e.target.value)} slotProps={{ inputLabel: { shrink: true } }} />
        {definition.period && (
          <TextField select size="small" label="Group by" value={granularity} onChange={(e) => setGranularity(e.target.value)} sx={{ minWidth: 120 }}>
            {GRANULARITIES.map((g) => <MenuItem key={g.value} value={g.value}>{g.label}</MenuItem>)}
          </TextField>
        )}
        {definition.outlet && (
          <TextField select size="small" label="Outlet" value={outletId} onChange={(e) => setOutletId(e.target.value)} sx={{ minWidth: 180 }}>
            <MenuItem value=""><em>All outlets</em></MenuItem>
            {(outlets.data ?? []).map((o) => <MenuItem key={o.id} value={o.id}>{o.name}</MenuItem>)}
          </TextField>
        )}
      </Stack>
      {error && <Alert severity="error" sx={{ mb: 2 }}>{errorMessage(error)}</Alert>}
      {isFetching && !report && <Box sx={{ display: 'flex', justifyContent: 'center', py: 4 }}><CircularProgress /></Box>}
      {report && (
        <Stack spacing={2}>
          {report.summary?.length > 0 && (
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
              {report.summary.map((m) => (
                <Paper key={m.label} variant="outlined" sx={{ p: 2, flex: 1 }}>
                  <Typography variant="body2" color="text.secondary">{m.label}</Typography>
                  <Typography variant="h5" fontWeight={600}>{formatCell(m.value, m.type) || '0'}</Typography>
                </Paper>
              ))}
            </Stack>
          )}
          <Typography variant="subtitle1" fontWeight={600}>{report.title}</Typography>
          <ReportTableView report={report} />
        </Stack>
      )}
    </>
  );
}

/** A failed download comes back as a Blob, so its JSON error has to be read before it can be shown. */
async function exportError(error) {
  const data = error?.response?.data;
  if (data instanceof Blob) {
    try {
      return JSON.parse(await data.text()).message ?? 'Export failed';
    } catch {
      return 'Export failed';
    }
  }
  return errorMessage(error);
}
