import { createContext, useCallback, useContext, useMemo, useState } from 'react';
import { Alert, Snackbar } from '@mui/material';

const NotifyContext = createContext(null);

export function NotifyProvider({ children }) {
  const [message, setMessage] = useState(null);

  const success = useCallback((text) => setMessage({ text, severity: 'success' }), []);
  const error = useCallback((text) => setMessage({ text, severity: 'error' }), []);
  const api = useMemo(() => ({ success, error }), [success, error]);

  return (
    <NotifyContext.Provider value={api}>
      {children}
      <Snackbar
        open={Boolean(message)}
        autoHideDuration={message?.severity === 'error' ? 8000 : 3500}
        onClose={() => setMessage(null)}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'center' }}
      >
        {message ? (
          <Alert severity={message.severity} variant="filled" onClose={() => setMessage(null)}>
            {message.text}
          </Alert>
        ) : undefined}
      </Snackbar>
    </NotifyContext.Provider>
  );
}

export function useNotify() {
  const ctx = useContext(NotifyContext);
  if (!ctx) throw new Error('useNotify must be used inside NotifyProvider');
  return ctx;
}
