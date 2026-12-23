import { useState } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { Alert, Box, Button, Paper, Stack, Typography } from '@mui/material';
import { z } from 'zod';
import { homeFor, useAuth } from '../auth/AuthContext.jsx';
import useZodForm from '../components/useZodForm.js';
import { TextInput } from '../components/fields.jsx';
import { errorMessage } from '../utils/format.js';

const schema = z.object({
  email: z.string().trim().min(1, 'Email is required').email('Enter a valid email'),
  password: z.string().min(1, 'Password is required'),
});

export default function Login() {
  const { user, login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [error, setError] = useState(null);
  const form = useZodForm(schema, { email: '', password: '' });

  if (user) return <Navigate to={homeFor(user.role)} replace />;

  const submit = form.handleSubmit(async (values) => {
    setError(null);
    try {
      const signedIn = await login(values.email, values.password);
      const from = location.state?.from?.pathname;
      navigate(from && from !== '/login' ? from : homeFor(signedIn.role), { replace: true });
    } catch (e) {
      setError(errorMessage(e));
    }
  });

  return (
    <Box sx={{ minHeight: '100vh', display: 'grid', placeItems: 'center', p: 2 }}>
      <Paper variant="outlined" sx={{ p: 4, width: '100%', maxWidth: 380 }}>
        <form onSubmit={submit} noValidate>
          <Stack spacing={2}>
            <Typography variant="h5" fontWeight={700} color="primary">
              MORI
            </Typography>
            <Typography variant="body2" color="text.secondary">
              Sign in to the back office
            </Typography>
            {error && <Alert severity="error">{error}</Alert>}
            <TextInput control={form.control} name="email" label="Email" type="email" autoComplete="username" />
            <TextInput control={form.control} name="password" label="Password" type="password" autoComplete="current-password" />
            <Button type="submit" variant="contained" disabled={form.formState.isSubmitting}>
              Sign in
            </Button>
          </Stack>
        </form>
      </Paper>
    </Box>
  );
}
