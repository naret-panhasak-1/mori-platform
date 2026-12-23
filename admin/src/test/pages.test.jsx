import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('../api/client.js', () => ({
  get: vi.fn(),
  post: vi.fn(),
  put: vi.fn(),
  del: vi.fn(),
  freshAccessToken: vi.fn(async () => 'token'),
  api: { post: vi.fn() },
  tokenStore: {
    get: vi.fn(() => ({ accessToken: 'a', refreshToken: 'r', user: { id: 'u1', email: 'root@mori.test', fullName: 'Root', role: 'SUPER_ADMIN' } })),
    set: vi.fn(),
    clear: vi.fn(),
  },
}));
vi.mock('../realtime/useOrderStream.js', () => ({ default: vi.fn(() => 'connected') }));

import { api, del, get, post, put, tokenStore } from '../api/client.js';
import { AuthProvider } from '../auth/AuthContext.jsx';
import { NotifyProvider } from '../components/Notify.jsx';
import Audit from '../pages/Audit.jsx';
import Campaigns from '../pages/Campaigns.jsx';
import Cards from '../pages/Cards.jsx';
import Customers from '../pages/Customers.jsx';
import Dashboard from '../pages/Dashboard.jsx';
import Login from '../pages/Login.jsx';
import Marketing from '../pages/Marketing.jsx';
import Menu from '../pages/Menu.jsx';
import Orders from '../pages/Orders.jsx';
import Outlets from '../pages/Outlets.jsx';
import Staff from '../pages/Staff.jsx';

const paged = (items) => ({ items, page: 0, size: 20, total: items.length });
const iso = '2026-10-01T10:00:00Z';

const outlet = { id: 'o1', name: 'MORI BKK1', address: 'Street 278', city: 'Phnom Penh', district: '', latitude: 11.55, longitude: 104.92, phone: '', openingHours: { daily: '08:00-21:00' }, status: 'ACTIVE', pickupEnabled: true, selfOrderEnabled: true, prepMinutes: 10 };
const category = { id: 'c1', name: 'Milk Tea', sortOrder: 1, active: true };
const group = { id: 'g1', name: 'Size', type: 'SIZE', minSelect: 1, maxSelect: 1, options: [{ id: 'op1', groupId: 'g1', name: 'Large', priceDelta: 0.75, sortOrder: 1, active: true }] };
const product = { id: 'p1', categoryId: 'c1', name: 'Brown Sugar Milk Tea', description: '', imageUrl: null, basePrice: 3.5, active: true, featured: true, sortOrder: 1, optionGroupIds: ['g1'] };

const fixtures = {
  '/admin/dashboard': { days: 7, totalSales: 123.5, paidOrders: 20, activeOrders: 3, cancelledOrders: 1, totalCustomers: 50, newCustomers: 4, ordersByStatus: { PAID: 2, COMPLETED: 18 }, salesByDay: [{ day: '2026-10-01', sales: 50, orders: 8 }], salesByOutlet: [{ name: 'MORI BKK1', quantity: 20, amount: 123.5 }], topProducts: [{ name: 'Brown Sugar Milk Tea', quantity: 30, amount: 105 }], loyalty: { pointsIssued: 1000, pointsRedeemed: 200, bubblesIssued: 500, bubblesRedeemed: 50 } },
  '/admin/outlets': [outlet],
  '/admin/orders': paged([{ id: 'ord1', orderNumber: 'M1001', customerName: 'Sok', customerPhone: '+85512345678', outletName: 'MORI BKK1', type: 'PICKUP', status: 'PAID', total: 7, currency: 'USD', createdAt: iso }]),
  '/admin/orders/ord1': { order: { id: 'ord1', orderNumber: 'M1001', outletName: 'MORI BKK1', type: 'PICKUP', status: 'PAID', items: [{ productName: 'Brown Sugar Milk Tea', quantity: 2, unitPrice: 3.5, lineTotal: 7, options: [{ name: 'Large' }] }], subtotal: 7, discountTotal: 0, pointsDiscount: 0, total: 7, currency: 'USD', createdAt: iso, timeline: [{ status: 'PAID', at: iso }] }, customerName: 'Sok', customerPhone: '+85512345678', payments: [] },
  '/admin/payments': paged([]),
  '/admin/catalog/categories': [category],
  '/admin/catalog/option-groups': [group],
  '/admin/catalog/products': paged([product]),
  '/admin/promotions': [{ id: 'pr1', title: '10% off', type: 'PERCENT_DISCOUNT', value: 10, minOrder: 5, memberOnly: false, usageLimit: null, usageCount: 2, startsAt: iso, endsAt: '2027-10-01T10:00:00Z', active: true, productIds: [], outletIds: [] }],
  '/admin/rewards': [{ id: 'rw1', name: 'Free topping', type: 'FREE_TOPPING', costBubbles: 10, value: 0, validityDays: 30, active: true }],
  '/admin/banners': [{ id: 'b1', title: 'Welcome banner', destination: 'mori://menu', sortOrder: 1, active: true, imageUrl: 'https://x/y.png' }],
  '/admin/loyalty/rules': { pointsPerUnit: 10, bubblesPerUnit: 1, redeemPointsPerUnit: 100, pointsExpiryDays: null },
  '/admin/customers': paged([{ id: 'cu1', fullName: 'Sok Dara', phone: '+85512345678', email: null, status: 'ACTIVE', createdAt: iso }]),
  '/admin/customers/cu1': { id: 'cu1', fullName: 'Sok Dara', phone: '+85512345678', email: null, preferredLanguage: 'en', status: 'ACTIVE', createdAt: iso, loyalty: { points: 450, bubbles: 30, redeemPointsPerUnit: 100 }, cards: [{ id: 'cd1', last4: '0001', status: 'ACTIVE', balance: 25, defaultCard: true }], recentOrders: [] },
  '/admin/cards': paged([{ id: 'cd1', last4: '0001', status: 'ACTIVE', balance: 25, userId: null, createdAt: iso }]),
  '/admin/campaigns': paged([{ id: 'cm1', title: 'Weekend deal', body: '10% off', audience: 'ALL', scheduledAt: iso, status: 'SCHEDULED', recipientCount: null }]),
  '/admin/users': paged([{ id: 'u2', email: 'manager@mori.test', fullName: 'BKK1 Manager', role: 'OUTLET_MANAGER', status: 'ACTIVE', createdAt: iso }]),
  '/admin/segments': [],
  '/admin/loyalty/tiers': [],
  '/admin/audit-logs': paged([{ id: 'a1', action: 'ORDER_REFUND', entityType: 'Order', entityId: 'ord1', actorId: 'u1', before: { status: 'PAID' }, after: { status: 'REFUNDED' }, ipAddress: '10.0.0.1', createdAt: iso }]),
};

function renderPage(element, path = '/') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <NotifyProvider>
        <MemoryRouter initialEntries={[path]}>
          <AuthProvider>{element}</AuthProvider>
        </MemoryRouter>
      </NotifyProvider>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  get.mockImplementation(async (url) => {
    if (!(url in fixtures)) throw new Error(`Unexpected GET ${url}`);
    return fixtures[url];
  });
  post.mockResolvedValue({});
  put.mockResolvedValue({});
  del.mockResolvedValue({});
});

describe('Login', () => {
  it('validates before calling the API', async () => {
    tokenStore.get.mockReturnValueOnce(null);
    renderPage(<Login />, '/login');
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText('Email is required')).toBeInTheDocument();
    expect(screen.getByText('Password is required')).toBeInTheDocument();
    expect(api.post).not.toHaveBeenCalled();
  });
});

describe('Dashboard', () => {
  it('shows KPIs and tables', async () => {
    renderPage(<Dashboard />);
    expect((await screen.findAllByText('$123.50')).length).toBeGreaterThan(0);
    expect(screen.getByText('20 paid orders')).toBeInTheDocument();
    expect(screen.getAllByText('Brown Sugar Milk Tea').length).toBeGreaterThan(0);
    expect(screen.getByText('Points issued: 1000')).toBeInTheDocument();
  });
});

describe('Orders', () => {
  it('opens an order, offers valid actions only and refunds with a reason', async () => {
    renderPage(<Orders />);
    fireEvent.click(await screen.findByText('M1001'));
    expect(await screen.findByText('Order M1001')).toBeInTheDocument();
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByRole('button', { name: 'Mark accepted' })).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'Cancel order' })).toBeInTheDocument();
    expect(within(dialog).queryByRole('button', { name: 'Mark paid' })).not.toBeInTheDocument();

    fireEvent.click(within(dialog).getByRole('button', { name: 'Refund' }));
    const reasonDialogs = await screen.findAllByRole('dialog');
    const reasonDialog = reasonDialogs[reasonDialogs.length - 1];
    const confirm = within(reasonDialog).getByRole('button', { name: 'Refund' });
    expect(confirm).toBeDisabled();
    fireEvent.change(within(reasonDialog).getByLabelText('Reason'), { target: { value: 'Wrong drink served' } });
    expect(confirm).toBeEnabled();
    fireEvent.click(confirm);
    await waitFor(() => expect(post).toHaveBeenCalledWith('/admin/orders/ord1/refund', { reason: 'Wrong drink served' }));
  });
});

describe('Menu', () => {
  it('lists products and validates the new product form', async () => {
    renderPage(<Menu />);
    expect(await screen.findByText('Brown Sugar Milk Tea')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'New product' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Name is required')).toBeInTheDocument();
    expect(screen.getByText('Choose a category')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it('creates a product with the right payload', async () => {
    renderPage(<Menu />);
    await screen.findByText('Brown Sugar Milk Tea');
    fireEvent.click(screen.getByRole('button', { name: 'New product' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Name'), { target: { value: 'Taro Milk Tea' } });
    fireEvent.mouseDown(within(dialog).getByLabelText('Category'));
    fireEvent.click(await screen.findByRole('option', { name: 'Milk Tea' }));
    fireEvent.change(within(dialog).getByLabelText('Base price (USD)'), { target: { value: '4.25' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(post).toHaveBeenCalled());
    const [url, body] = post.mock.calls[0];
    expect(url).toBe('/admin/catalog/products');
    expect(body).toMatchObject({ name: 'Taro Milk Tea', categoryId: 'c1', basePrice: 4.25, active: true, featured: false, optionGroupIds: [] });
    expect(body.description).toBeNull();
  });

  it('shows option groups and their options', async () => {
    renderPage(<Menu />);
    await screen.findByText('Brown Sugar Milk Tea');
    fireEvent.click(screen.getByRole('tab', { name: 'Option groups' }));
    expect((await screen.findAllByText('Size')).length).toBeGreaterThan(0);
    expect(screen.getByText('choose 1–1')).toBeInTheDocument();
  });
});

describe('Outlets', () => {
  it('lists outlets and validates the form', async () => {
    renderPage(<Outlets />);
    expect(await screen.findByText('MORI BKK1')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'New outlet' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Opening hours (JSON)'), { target: { value: 'not json' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Name is required')).toBeInTheDocument();
    expect(screen.getByText(/Must be a JSON object/)).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });
});

describe('Marketing', () => {
  it('shows promotions, rewards, banners and loyalty rules', async () => {
    renderPage(<Marketing />);
    expect(await screen.findByText('10% off')).toBeInTheDocument();
    expect(screen.getByText('10%')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('tab', { name: 'Rewards' }));
    expect((await screen.findAllByText('Free topping')).length).toBeGreaterThan(0);
    fireEvent.click(screen.getByRole('tab', { name: 'Banners' }));
    expect(await screen.findByText('Welcome banner')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('tab', { name: 'Loyalty rules' }));
    await waitFor(() => expect(screen.getByLabelText('Points needed to redeem $1')).toHaveValue(100));
    expect(screen.getByLabelText('Points earned per $1 spent')).toHaveValue(10);
  });

  it('rejects an invalid percentage', async () => {
    renderPage(<Marketing />);
    await screen.findByText('10% off');
    fireEvent.click(screen.getByRole('button', { name: 'New promotion' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Title'), { target: { value: 'Big deal' } });
    fireEvent.change(within(dialog).getByLabelText('Percent off (1–100)'), { target: { value: '150' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('A percentage must be between 1 and 100')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it('saves loyalty rules', async () => {
    renderPage(<Marketing />);
    await screen.findByText('10% off');
    fireEvent.click(screen.getByRole('tab', { name: 'Loyalty rules' }));
    await waitFor(() => expect(screen.getByLabelText('Points earned per $1 spent')).toHaveValue(10));
    fireEvent.change(screen.getByLabelText('Points needed to redeem $1'), { target: { value: '200' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save rules' }));
    await waitFor(() => expect(put).toHaveBeenCalledWith('/admin/loyalty/rules', { pointsPerUnit: 10, bubblesPerUnit: 1, redeemPointsPerUnit: 200, pointsExpiryDays: null }));
  });
});

describe('Customers', () => {
  it('shows the customer detail with loyalty and cards', async () => {
    renderPage(<Customers />);
    fireEvent.click(await screen.findByText('Sok Dara'));
    expect(await screen.findByText('450')).toBeInTheDocument();
    expect(screen.getByText('•••• 0001 (default)')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Lock account' })).toBeInTheDocument();
  });
});

describe('Cards', () => {
  it('lists cards and validates the issue form', async () => {
    renderPage(<Cards />);
    expect(await screen.findByText('•••• 0001')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Issue card' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Card number'), { target: { value: '12ab' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Issue card' }));
    expect(await screen.findByText('Digits only, 12 to 19 long')).toBeInTheDocument();
    expect(screen.getByText('4 to 6 digits')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });
});

describe('Campaigns', () => {
  it('lists campaigns and sends a new one immediately', async () => {
    renderPage(<Campaigns />);
    expect(await screen.findByText('Weekend deal')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'New campaign' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Title'), { target: { value: 'Flash sale' } });
    fireEvent.change(within(dialog).getByLabelText('Message'), { target: { value: 'Buy one get one' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Send now' }));
    await waitFor(() => expect(post).toHaveBeenCalled());
    expect(post.mock.calls[0][0]).toBe('/admin/campaigns');
    expect(post.mock.calls[0][1]).toMatchObject({ title: 'Flash sale', audience: 'ALL', category: 'PROMOTION', scheduledAt: null, deepLink: null });
  });
});

describe('Staff', () => {
  it('lists back-office users and enforces the password policy', async () => {
    renderPage(<Staff />);
    expect(await screen.findByText('BKK1 Manager')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'New user' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Full name'), { target: { value: 'New Person' } });
    fireEvent.change(within(dialog).getByLabelText('Email'), { target: { value: 'new@mori.test' } });
    fireEvent.change(within(dialog).getByLabelText('Initial password'), { target: { value: 'onlyletterspassword' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Must include a letter and a digit')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });
});

describe('Audit', () => {
  it('lists entries and shows before/after', async () => {
    renderPage(<Audit />);
    fireEvent.click(await screen.findByText('ORDER_REFUND'));
    expect(await screen.findByText(/"status": "REFUNDED"/)).toBeInTheDocument();
    expect(screen.getByText(/"status": "PAID"/)).toBeInTheDocument();
  });
});

describe('Routing', () => {
  it('sends signed-out visitors to the login page', async () => {
    const { default: App } = await import('../App.jsx');
    const { tokenStore } = await import('../api/client.js');
    tokenStore.get.mockReturnValueOnce(null);
    render(
      <QueryClientProvider client={new QueryClient()}>
        <NotifyProvider>
          <MemoryRouter initialEntries={['/orders']}>
            <AuthProvider>
              <Routes>
                <Route path="*" element={<App />} />
              </Routes>
            </AuthProvider>
          </MemoryRouter>
        </NotifyProvider>
      </QueryClientProvider>,
    );
    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeInTheDocument();
  });
});
