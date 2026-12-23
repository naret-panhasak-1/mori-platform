import { useCallback, useEffect, useRef, useState } from 'react';
import { Alert, Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, Stack, TextField, Typography } from '@mui/material';
import jsQR from 'jsqr';
import { post } from '../api/client.js';
import { errorMessage, humanize } from '../utils/format.js';

const SCAN_INTERVAL_MS = 250;

/** Maps what the server says about a scanned code to what the person at the counter should do. */
export const RESULT_VIEW = {
  READY_FOR_HANDOVER: { severity: 'success', text: 'Ready to hand over.' },
  NOT_READY: { severity: 'warning', text: 'This order is not ready yet. Do not hand it over.' },
  ALREADY_COMPLETED: { severity: 'info', text: 'This order was already collected.' },
  NOT_COLLECTABLE: { severity: 'error', text: 'This order cannot be collected (it was cancelled or refunded).' },
};

/**
 * Scans a customer's pickup QR with the device camera, a handheld scanner, or a pasted code, shows the order, and
 * completes it once the staff member confirms the handover.
 */
export default function PickupScanDialog({ open, onClose, onCompleted }) {
  const videoRef = useRef(null);
  const [code, setCode] = useState('');
  const [lookup, setLookup] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState(null);
  const [cameraNote, setCameraNote] = useState('');
  const handledRef = useRef(false);

  const reset = useCallback(() => {
    handledRef.current = false;
    setCode('');
    setLookup(null);
    setError('');
    setDone(null);
  }, []);

  useEffect(() => {
    if (open) reset();
  }, [open, reset]);

  const check = useCallback(async (value) => {
    const trimmed = value.trim();
    if (!trimmed || handledRef.current) return;
    handledRef.current = true;
    setBusy(true);
    setError('');
    try {
      setLookup(await post('/kitchen/pickup/lookup', { code: trimmed }));
    } catch (e) {
      setError(errorMessage(e));
      handledRef.current = false;
    } finally {
      setBusy(false);
    }
  }, []);

  // Camera scanning. Needs HTTPS (or localhost) and permission; otherwise the typed/handheld scanner path remains.
  useEffect(() => {
    if (!open || lookup || done) return undefined;
    if (!navigator.mediaDevices?.getUserMedia) {
      setCameraNote('The camera is not available here. Type or paste the code, or use a handheld scanner.');
      return undefined;
    }
    let stream;
    let timer;
    let cancelled = false;
    const canvas = document.createElement('canvas');
    navigator.mediaDevices
      .getUserMedia({ video: { facingMode: 'environment' } })
      .then((s) => {
        if (cancelled) {
          s.getTracks().forEach((t) => t.stop());
          return;
        }
        stream = s;
        setCameraNote('');
        const video = videoRef.current;
        if (!video) return;
        video.srcObject = s;
        video.play().catch(() => {});
        timer = setInterval(() => {
          if (handledRef.current || video.readyState < 2 || !video.videoWidth) return;
          canvas.width = video.videoWidth;
          canvas.height = video.videoHeight;
          const context = canvas.getContext('2d', { willReadFrequently: true });
          context.drawImage(video, 0, 0, canvas.width, canvas.height);
          const image = context.getImageData(0, 0, canvas.width, canvas.height);
          const found = jsQR(image.data, image.width, image.height);
          if (found?.data) check(found.data);
        }, SCAN_INTERVAL_MS);
      })
      .catch(() => setCameraNote('Camera permission was not given. Type or paste the code, or use a handheld scanner.'));
    return () => {
      cancelled = true;
      clearInterval(timer);
      stream?.getTracks().forEach((t) => t.stop());
    };
  }, [open, lookup, done, check]);

  const complete = async () => {
    setBusy(true);
    setError('');
    try {
      await post(`/kitchen/orders/${lookup.order.id}/status`, { status: 'COMPLETED' });
      setDone(lookup.order);
      setLookup(null);
      onCompleted?.();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  const view = lookup ? RESULT_VIEW[lookup.result] : null;

  return (
    <Dialog open={open} onClose={onClose} fullWidth maxWidth="sm">
      <DialogTitle>Scan pickup QR</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ pt: 1 }}>
          {error && <Alert severity="error">{error}</Alert>}

          {done && (
            <Alert severity="success">
              Order {done.orderNumber} handed over and completed.
            </Alert>
          )}

          {!lookup && !done && (
            <>
              <Box sx={{ borderRadius: 1, overflow: 'hidden', bgcolor: 'grey.900', minHeight: 120 }}>
                <video ref={videoRef} muted playsInline style={{ width: '100%', display: cameraNote ? 'none' : 'block' }} />
              </Box>
              {cameraNote && <Alert severity="info">{cameraNote}</Alert>}
              <TextField
                label="Pickup code"
                value={code}
                autoFocus
                onChange={(e) => setCode(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    e.preventDefault();
                    check(code);
                  }
                }}
                helperText="A handheld scanner types the code and presses Enter by itself."
              />
            </>
          )}

          {lookup && view && (
            <>
              <Alert severity={view.severity}>{view.text}</Alert>
              <Box>
                <Typography variant="h5" fontWeight={700}>
                  {lookup.order.orderNumber}
                </Typography>
                <Typography variant="body2" color="text.secondary">
                  Status: {humanize(lookup.order.status)}
                </Typography>
                <Stack spacing={0.5} sx={{ mt: 1.5 }}>
                  {lookup.order.items.map((item, index) => (
                    <Box key={index}>
                      <Typography fontWeight={600}>
                        {item.quantity} × {item.productName}
                      </Typography>
                      {(item.options ?? []).length > 0 && (
                        <Typography variant="body2" color="text.secondary">
                          {item.options.map((o) => o.name).join(' · ')}
                        </Typography>
                      )}
                    </Box>
                  ))}
                </Stack>
              </Box>
            </>
          )}
        </Stack>
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        {(lookup || done) && (
          <Button onClick={reset} disabled={busy}>
            Scan another
          </Button>
        )}
        {lookup?.result === 'READY_FOR_HANDOVER' && (
          <Button variant="contained" onClick={complete} disabled={busy}>
            Hand over and complete
          </Button>
        )}
        {!lookup && !done && (
          <Button variant="contained" onClick={() => check(code)} disabled={busy || !code.trim()}>
            Check code
          </Button>
        )}
        <Button onClick={onClose}>Close</Button>
      </DialogActions>
    </Dialog>
  );
}
