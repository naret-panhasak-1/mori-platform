import { useState } from 'react';
import { NavLink, Outlet } from 'react-router-dom';
import {
  AppBar,
  Box,
  Button,
  Divider,
  Drawer,
  IconButton,
  List,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  Toolbar,
  Typography,
  useMediaQuery,
  useTheme,
} from '@mui/material';
import MenuIcon from '@mui/icons-material/MenuOutlined';
import DashboardIcon from '@mui/icons-material/DashboardOutlined';
import OrdersIcon from '@mui/icons-material/ReceiptLongOutlined';
import MenuBookIcon from '@mui/icons-material/RestaurantMenuOutlined';
import StoreIcon from '@mui/icons-material/StorefrontOutlined';
import OfferIcon from '@mui/icons-material/LocalOfferOutlined';
import PeopleIcon from '@mui/icons-material/PeopleOutlined';
import CardIcon from '@mui/icons-material/CreditCardOutlined';
import CampaignIcon from '@mui/icons-material/CampaignOutlined';
import HistoryIcon from '@mui/icons-material/HistoryOutlined';
import StaffIcon from '@mui/icons-material/AdminPanelSettingsOutlined';
import KitchenIcon from '@mui/icons-material/SoupKitchenOutlined';
import SupportIcon from '@mui/icons-material/SupportAgentOutlined';
import SegmentsIcon from '@mui/icons-material/GroupsOutlined';
import ReportsIcon from '@mui/icons-material/AssessmentOutlined';
import { ADMIN_ROLES, ALL_ROLES, useAuth } from '../auth/AuthContext.jsx';
import { humanize } from '../utils/format.js';

const DRAWER_WIDTH = 232;

export const NAV_ITEMS = [
  { to: '/dashboard', label: 'Dashboard', icon: <DashboardIcon />, roles: ADMIN_ROLES, permission: 'VIEW_REPORTS' },
  { to: '/kitchen', label: 'Kitchen', icon: <KitchenIcon />, roles: ALL_ROLES },
  { to: '/orders', label: 'Orders', icon: <OrdersIcon />, roles: ADMIN_ROLES, permission: 'VIEW_ORDERS' },
  { to: '/menu', label: 'Menu', icon: <MenuBookIcon />, roles: ADMIN_ROLES, permission: 'MANAGE_PRODUCTS' },
  { to: '/outlets', label: 'Outlets', icon: <StoreIcon />, roles: ADMIN_ROLES, permission: 'MANAGE_OUTLETS' },
  { to: '/marketing', label: 'Marketing', icon: <OfferIcon />, roles: ADMIN_ROLES, permission: 'MANAGE_PROMOTIONS' },
  { to: '/customers', label: 'Customers', icon: <PeopleIcon />, roles: ADMIN_ROLES, permission: 'MANAGE_CUSTOMERS' },
  { to: '/cards', label: 'Cards', icon: <CardIcon />, roles: ADMIN_ROLES, permission: 'MANAGE_CUSTOMERS' },
  { to: '/segments', label: 'Segments', icon: <SegmentsIcon />, roles: ADMIN_ROLES, permission: 'MANAGE_CUSTOMERS' },
  { to: '/support', label: 'Support', icon: <SupportIcon />, roles: ADMIN_ROLES, permission: 'MANAGE_CUSTOMERS' },
  { to: '/campaigns', label: 'Campaigns', icon: <CampaignIcon />, roles: ADMIN_ROLES, permission: 'SEND_NOTIFICATIONS' },
  { to: '/reports', label: 'Reports', icon: <ReportsIcon />, roles: ADMIN_ROLES, permission: 'VIEW_REPORTS' },
  { to: '/audit', label: 'Audit log', icon: <HistoryIcon />, roles: ADMIN_ROLES, permission: 'VIEW_REPORTS' },
  { to: '/staff', label: 'Staff', icon: <StaffIcon />, roles: ['SUPER_ADMIN', 'ADMIN'], permission: 'MANAGE_ADMINS' },
];

export default function Layout() {
  const theme = useTheme();
  const desktop = useMediaQuery(theme.breakpoints.up('md'));
  const [open, setOpen] = useState(false);
  const { user, logout, can } = useAuth();

  const items = NAV_ITEMS.filter((item) => item.roles.includes(user.role) && (!item.permission || can(item.permission)));
  const drawer = (
    <Box sx={{ width: DRAWER_WIDTH }} role="navigation">
      <Toolbar>
        <Typography variant="h6" fontWeight={700} color="primary">
          MORI
        </Typography>
      </Toolbar>
      <Divider />
      <List>
        {items.map((item) => (
          <ListItemButton key={item.to} component={NavLink} to={item.to} onClick={() => setOpen(false)} sx={{ '&.active': { bgcolor: 'action.selected' } }}>
            <ListItemIcon sx={{ minWidth: 40 }}>{item.icon}</ListItemIcon>
            <ListItemText primary={item.label} />
          </ListItemButton>
        ))}
      </List>
    </Box>
  );

  return (
    <Box sx={{ display: 'flex', minHeight: '100vh' }}>
      <AppBar position="fixed" color="inherit" elevation={0} sx={{ borderBottom: 1, borderColor: 'divider', zIndex: (t) => t.zIndex.drawer + 1 }}>
        <Toolbar>
          {!desktop && (
            <IconButton edge="start" onClick={() => setOpen(true)} aria-label="Open menu" sx={{ mr: 1 }}>
              <MenuIcon />
            </IconButton>
          )}
          <Typography variant="subtitle1" fontWeight={600} sx={{ flexGrow: 1 }}>
            MORI {ADMIN_ROLES.includes(user.role) ? 'Admin' : 'Outlet'}
          </Typography>
          <Typography variant="body2" color="text.secondary" sx={{ mr: 2, display: { xs: 'none', sm: 'block' } }}>
            {user.fullName ?? user.email} · {humanize(user.role)}
          </Typography>
          <Button onClick={logout} size="small">
            Sign out
          </Button>
        </Toolbar>
      </AppBar>
      <Drawer
        variant={desktop ? 'permanent' : 'temporary'}
        open={desktop || open}
        onClose={() => setOpen(false)}
        sx={{ width: desktop ? DRAWER_WIDTH : 0, flexShrink: 0, '& .MuiDrawer-paper': { width: DRAWER_WIDTH, boxSizing: 'border-box' } }}
      >
        {drawer}
      </Drawer>
      <Box component="main" sx={{ flexGrow: 1, p: { xs: 2, md: 3 }, minWidth: 0 }}>
        <Toolbar />
        <Outlet />
      </Box>
    </Box>
  );
}
