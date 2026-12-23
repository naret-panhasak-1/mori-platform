import { createTheme } from '@mui/material/styles';

export default createTheme({
  palette: {
    primary: { main: '#7a4e2d' },
    secondary: { main: '#c58b4b' },
    background: { default: '#faf7f4' },
  },
  shape: { borderRadius: 8 },
  typography: { fontFamily: 'Inter, system-ui, -apple-system, "Segoe UI", Roboto, sans-serif' },
  components: {
    MuiButton: { defaultProps: { disableElevation: true }, styleOverrides: { root: { textTransform: 'none' } } },
    MuiTab: { styleOverrides: { root: { textTransform: 'none' } } },
  },
});
