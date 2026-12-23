import { Suspense, lazy } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { Box, CircularProgress } from '@mui/material';
import Layout from './components/Layout.jsx';
import RequireRole from './auth/RequireRole.jsx';
import { ADMIN_ROLES, ALL_ROLES, homeFor, useAuth } from './auth/AuthContext.jsx';
import Login from './pages/Login.jsx';

const Dashboard = lazy(() => import('./pages/Dashboard.jsx'));
const Kitchen = lazy(() => import('./pages/Kitchen.jsx'));
const Orders = lazy(() => import('./pages/Orders.jsx'));
const Menu = lazy(() => import('./pages/Menu.jsx'));
const Outlets = lazy(() => import('./pages/Outlets.jsx'));
const Marketing = lazy(() => import('./pages/Marketing.jsx'));
const Customers = lazy(() => import('./pages/Customers.jsx'));
const Cards = lazy(() => import('./pages/Cards.jsx'));
const Campaigns = lazy(() => import('./pages/Campaigns.jsx'));
const Audit = lazy(() => import('./pages/Audit.jsx'));
const Staff = lazy(() => import('./pages/Staff.jsx'));
const Support = lazy(() => import('./pages/Support.jsx'));
const Segments = lazy(() => import('./pages/Segments.jsx'));
const Reports = lazy(() => import('./pages/Reports.jsx'));

const guard = (roles, element, permission) => (
  <RequireRole roles={roles} permission={permission}>{element}</RequireRole>
);

function Home() {
  const { user } = useAuth();
  return <Navigate to={user ? homeFor(user.role) : '/login'} replace />;
}

export default function App() {
  return (
    <Suspense
      fallback={
        <Box sx={{ display: 'grid', placeItems: 'center', minHeight: '60vh' }}>
          <CircularProgress />
        </Box>
      }
    >
      <Routes>
        <Route path="/login" element={<Login />} />
        <Route element={<RequireRole roles={ALL_ROLES}><Layout /></RequireRole>}>
          <Route path="/" element={<Home />} />
          <Route path="/kitchen" element={guard(ALL_ROLES, <Kitchen />)} />
          <Route path="/dashboard" element={guard(ADMIN_ROLES, <Dashboard />, 'VIEW_REPORTS')} />
          <Route path="/orders" element={guard(ADMIN_ROLES, <Orders />, 'VIEW_ORDERS')} />
          <Route path="/menu" element={guard(ADMIN_ROLES, <Menu />, 'MANAGE_PRODUCTS')} />
          <Route path="/outlets" element={guard(ADMIN_ROLES, <Outlets />, 'MANAGE_OUTLETS')} />
          <Route path="/marketing" element={guard(ADMIN_ROLES, <Marketing />, 'MANAGE_PROMOTIONS')} />
          <Route path="/customers" element={guard(ADMIN_ROLES, <Customers />, 'MANAGE_CUSTOMERS')} />
          <Route path="/cards" element={guard(ADMIN_ROLES, <Cards />, 'MANAGE_CUSTOMERS')} />
          <Route path="/campaigns" element={guard(ADMIN_ROLES, <Campaigns />, 'SEND_NOTIFICATIONS')} />
          <Route path="/support" element={guard(ADMIN_ROLES, <Support />, 'MANAGE_CUSTOMERS')} />
          <Route path="/segments" element={guard(ADMIN_ROLES, <Segments />, 'MANAGE_CUSTOMERS')} />
          <Route path="/reports" element={guard(ADMIN_ROLES, <Reports />, 'VIEW_REPORTS')} />
          <Route path="/audit" element={guard(ADMIN_ROLES, <Audit />, 'VIEW_REPORTS')} />
          <Route path="/staff" element={guard(['SUPER_ADMIN', 'ADMIN'], <Staff />, 'MANAGE_ADMINS')} />
        </Route>
        <Route path="*" element={<Home />} />
      </Routes>
    </Suspense>
  );
}
