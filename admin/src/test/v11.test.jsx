import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('../api/client.js', () => ({
  get: vi.fn(),
  post: vi.fn(),
  put: vi.fn(),
  del: vi.fn(),
  download: vi.fn(),
  freshAccessToken: vi.fn(async () => 'token'),
  api: { post: vi.fn() },
  tokenStore: {
    get: vi.fn(() => ({ accessToken: 'a', refreshToken: 'r', user: { id: 'u1', email: 'root@mori.test', fullName: 'Root', role: 'SUPER_ADMIN' } })),
    set: vi.fn(),
    clear: vi.fn(),
  },
}));

import { del, download, get, post, put } from '../api/client.js';
import { AuthProvider } from '../auth/AuthContext.jsx';
import { NotifyProvider } from '../components/Notify.jsx';
import Campaigns from '../pages/Campaigns.jsx';
import Marketing from '../pages/Marketing.jsx';
import Reports from '../pages/Reports.jsx';
import Segments from '../pages/Segments.jsx';
import Support from '../pages/Support.jsx';

const iso = '2026-10-01T10:00:00Z';
const paged = (items) => ({ items, page: 0, size: 20, total: items.length });

const coupon = { id: 'cp1', code: 'WELCOME', title: 'Welcome coupon', description: null, type: 'FIXED_DISCOUNT', value: 1, minOrder: 3, startsAt: iso, endsAt: '2027-10-01T10:00:00Z', usageLimit: null, perUserLimit: 1, memberOnly: false, listed: true, active: true, productIds: [], outletIds: [], claimCount: 12, usedCount: 5 };
const tier = { id: 't1', name: 'Silver', minSpend: 50, bonusPointsPercent: 5, benefits: '5% extra points', active: true };
const segment = { id: 's1', name: 'Loyal regulars', description: null, rules: { minOrders: 5 }, active: true, customerCount: 7, createdAt: iso };
const ticket = { id: 'tk1', ticketNumber: 'T1001', category: 'MISSING_POINTS', subject: 'Points missing', status: 'OPEN', customerName: 'Sok Dara', customerPhone: '+85512345678', createdAt: iso, updatedAt: iso };
const salesReport = {
  key: 'sales', title: 'Sales', from: '2026-11-01', to: '2026-11-02', granularity: 'DAY',
  columns: [{ key: 'period', label: 'Period', type: 'date' }, { key: 'orders', label: 'Orders', type: 'integer' }, { key: 'revenue', label: 'Revenue', type: 'money' }],
  rows: [['2026-11-01', 4, 229], ['2026-11-02', 0, 0]],
  totals: ['Total', 4, 229],
  summary: [{ label: 'Revenue', value: 229, type: 'money' }],
};

const fixtures = {
  '/admin/coupons': [coupon],
  '/admin/loyalty/tiers': [tier],
  '/admin/promotions': [], '/admin/rewards': [], '/admin/banners': [],
  '/admin/outlets': [{ id: 'o1', name: 'MORI BKK1' }],
  '/admin/catalog/products': paged([{ id: 'p1', name: 'Brown Sugar Milk Tea' }]),
  '/admin/support/tickets': paged([ticket]),
  '/admin/support/tickets/tk1': { ...ticket, customerId: 'cu1', orderId: null, orderNumber: 'M1001', messages: [{ id: 'm1', authorType: 'CUSTOMER', body: 'I did not get my points', createdAt: iso }] },
  '/admin/support/faq': [{ id: 'f1', question: 'How do I earn points?', answer: 'Order drinks.', sortOrder: 1, active: true }],
  '/admin/support/contact': { phone: '012 345 678', email: 'help@mori.test', hours: '8-9' },
  '/admin/segments': [segment],
  '/admin/segments/s1/customers': { items: [{ id: 'cu1', fullName: 'Sok Dara', phone: '+85512345678', orders: 6, spend: 80, lastOrderAt: iso, tier: 'Silver' }], page: 0, size: 20, total: 1 },
  '/admin/reports/sales': salesReport,
};

function renderPage(element) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <NotifyProvider>
        <MemoryRouter>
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
  download.mockResolvedValue();
});

describe('Coupons', () => {
  it('lists coupons with their claim counts', async () => {
    renderPage(<Marketing />);
    fireEvent.click(await screen.findByRole('tab', { name: 'Coupons' }));
    expect(await screen.findByText('Welcome coupon')).toBeInTheDocument();
    expect(screen.getByText('WELCOME')).toBeInTheDocument();
    expect(screen.getByText('12 / 5')).toBeInTheDocument();
  });

  it('creates a coupon with an upper-cased code and ISO dates', async () => {
    renderPage(<Marketing />);
    fireEvent.click(await screen.findByRole('tab', { name: 'Coupons' }));
    await screen.findByText('Welcome coupon');
    fireEvent.click(screen.getByRole('button', { name: 'New coupon' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Code'), { target: { value: 'spring10' } });
    fireEvent.change(within(dialog).getByLabelText('Title'), { target: { value: 'Spring' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(post).toHaveBeenCalled());
    expect(post.mock.calls[0][0]).toBe('/admin/coupons');
    expect(post.mock.calls[0][1]).toMatchObject({ code: 'SPRING10', title: 'Spring', type: 'FIXED_DISCOUNT', value: 1, perUserLimit: 1, usageLimit: null, description: null, listed: true });
    expect(post.mock.calls[0][1].startsAt).toMatch(/Z$/);
  });

  it('rejects a badly formed coupon code', async () => {
    renderPage(<Marketing />);
    fireEvent.click(await screen.findByRole('tab', { name: 'Coupons' }));
    await screen.findByText('Welcome coupon');
    fireEvent.click(screen.getByRole('button', { name: 'New coupon' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Code'), { target: { value: 'a b' } });
    fireEvent.change(within(dialog).getByLabelText('Title'), { target: { value: 'X' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Use 3-40 letters, digits, dashes or underscores')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it('locks the code once customers have claimed the coupon', async () => {
    renderPage(<Marketing />);
    fireEvent.click(await screen.findByRole('tab', { name: 'Coupons' }));
    await screen.findByText('Welcome coupon');
    fireEvent.click(screen.getByRole('button', { name: 'Edit' }));
    const dialog = await screen.findByRole('dialog');
    await waitFor(() => expect(within(dialog).getByLabelText('Code')).toHaveValue('WELCOME'));
    expect(within(dialog).getByLabelText('Code')).toBeDisabled();
  });
});

describe('Membership tiers', () => {
  it('lists tiers and creates one', async () => {
    renderPage(<Marketing />);
    fireEvent.click(await screen.findByRole('tab', { name: 'Membership tiers' }));
    expect(await screen.findByText('Silver')).toBeInTheDocument();
    expect(screen.getByText('+5%')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'New tier' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Name'), { target: { value: 'Gold' } });
    fireEvent.change(within(dialog).getByLabelText('Reached after spending'), { target: { value: '150' } });
    fireEvent.change(within(dialog).getByLabelText('Bonus points (%)'), { target: { value: '10' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(post).toHaveBeenCalled());
    expect(post.mock.calls[0]).toEqual(['/admin/loyalty/tiers', { name: 'Gold', minSpend: 150, bonusPointsPercent: 10, benefits: null, active: true }]);
  });

  it('rejects a bonus above 100%', async () => {
    renderPage(<Marketing />);
    fireEvent.click(await screen.findByRole('tab', { name: 'Membership tiers' }));
    await screen.findByText('Silver');
    fireEvent.click(screen.getByRole('button', { name: 'New tier' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Name'), { target: { value: 'Gold' } });
    fireEvent.change(within(dialog).getByLabelText('Bonus points (%)'), { target: { value: '150' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('At most 100')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });
});

describe('Support', () => {
  it('lists requests, opens one and sends a reply', async () => {
    renderPage(<Support />);
    expect(await screen.findByText('T1001')).toBeInTheDocument();
    fireEvent.click(screen.getByText('T1001'));
    const dialog = await screen.findByRole('dialog');
    expect(await within(dialog).findByText('I did not get my points')).toBeInTheDocument();
    fireEvent.change(within(dialog).getByLabelText('Reply'), { target: { value: 'Fixed, sorry!' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Send reply' }));
    await waitFor(() => expect(post).toHaveBeenCalledWith('/admin/support/tickets/tk1/messages', { body: 'Fixed, sorry!' }));
  });

  it('does not offer a reply box on a closed request', async () => {
    fixtures['/admin/support/tickets/tk1'] = { ...fixtures['/admin/support/tickets/tk1'], status: 'CLOSED' };
    try {
      renderPage(<Support />);
      fireEvent.click(await screen.findByText('T1001'));
      const dialog = await screen.findByRole('dialog');
      expect(await within(dialog).findByText(/This request is closed/)).toBeInTheDocument();
      expect(within(dialog).queryByRole('button', { name: 'Send reply' })).not.toBeInTheDocument();
    } finally {
      fixtures['/admin/support/tickets/tk1'].status = 'OPEN';
    }
  });

  it('creates an FAQ entry and saves contact details', async () => {
    renderPage(<Support />);
    fireEvent.click(await screen.findByRole('tab', { name: 'FAQ' }));
    expect(await screen.findByText('How do I earn points?')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'New FAQ' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Question'), { target: { value: 'Where are you?' } });
    fireEvent.change(within(dialog).getByLabelText('Answer'), { target: { value: 'Phnom Penh' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(post).toHaveBeenCalledWith('/admin/support/faq', { question: 'Where are you?', answer: 'Phnom Penh', sortOrder: 0, active: true }));

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    fireEvent.click(screen.getByRole('tab', { name: 'Contact details' }));
    await waitFor(() => expect(screen.getByLabelText('Phone')).toHaveValue('012 345 678'));
    fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'not-an-email' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save contact details' }));
    expect(await screen.findByText('Enter a valid email')).toBeInTheDocument();
    expect(put).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'new@mori.test' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save contact details' }));
    await waitFor(() => expect(put).toHaveBeenCalledWith('/admin/support/contact', { phone: '012 345 678', email: 'new@mori.test', hours: '8-9' }));
  });
});

describe('Segments', () => {
  it('lists segments with readable rules and their customers', async () => {
    renderPage(<Segments />);
    expect(await screen.findByText('Loyal regulars')).toBeInTheDocument();
    expect(screen.getByText('5+ orders')).toBeInTheDocument();
    expect(screen.getByText('7')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Customers' }));
    expect(await screen.findByText('Sok Dara')).toBeInTheDocument();
    expect(screen.getByText('$80.00')).toBeInTheDocument();
  });

  it('refuses to save a segment without any condition', async () => {
    renderPage(<Segments />);
    await screen.findByText('Loyal regulars');
    fireEvent.click(screen.getByRole('button', { name: 'New segment' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Name'), { target: { value: 'Empty' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    expect(await within(dialog).findByText('Add at least one condition')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it('saves only the conditions that were filled in and previews the match count', async () => {
    post.mockImplementation(async (url) => (url === '/admin/segments/preview' ? { count: 3 } : {}));
    renderPage(<Segments />);
    await screen.findByText('Loyal regulars');
    fireEvent.click(screen.getByRole('button', { name: 'New segment' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Name'), { target: { value: 'Big spenders' } });
    fireEvent.change(within(dialog).getByLabelText('Spent at least'), { target: { value: '100' } });
    fireEvent.change(within(dialog).getByLabelText('No order for (days)'), { target: { value: '30' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Count matching customers' }));
    expect(await within(dialog).findByText('3 customers match right now')).toBeInTheDocument();
    expect(post).toHaveBeenCalledWith('/admin/segments/preview', { rules: { minSpend: 100, inactiveDays: 30 } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(post).toHaveBeenCalledWith('/admin/segments', { name: 'Big spenders', description: null, active: true, rules: { minSpend: 100, inactiveDays: 30 } }));
  });

  it('rejects a minimum above the maximum', async () => {
    renderPage(<Segments />);
    await screen.findByText('Loyal regulars');
    fireEvent.click(screen.getByRole('button', { name: 'New segment' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Name'), { target: { value: 'Odd' } });
    fireEvent.change(within(dialog).getByLabelText('At least this many orders'), { target: { value: '9' } });
    fireEvent.change(within(dialog).getByLabelText('At most this many orders'), { target: { value: '2' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }));
    expect(await within(dialog).findByText('The minimum number of orders is above the maximum')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });
});

describe('Campaign audience', () => {
  it('can target a segment', async () => {
    fixtures['/admin/campaigns'] = paged([]);
    renderPage(<Campaigns />);
    fireEvent.click(await screen.findByRole('button', { name: 'New campaign' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText('Title'), { target: { value: 'Come back' } });
    fireEvent.change(within(dialog).getByLabelText('Message'), { target: { value: 'We miss you' } });
    fireEvent.mouseDown(within(dialog).getByLabelText('Audience'));
    fireEvent.click(await screen.findByRole('option', { name: 'A customer segment' }));
    fireEvent.click(within(dialog).getByRole('button', { name: 'Send now' }));
    expect(await within(dialog).findByText('Choose a segment')).toBeInTheDocument();
    fireEvent.mouseDown(within(dialog).getByLabelText('Segment'));
    fireEvent.click(await screen.findByRole('option', { name: 'Loyal regulars (7)' }));
    fireEvent.click(within(dialog).getByRole('button', { name: 'Send now' }));
    await waitFor(() => expect(post).toHaveBeenCalled());
    expect(post.mock.calls[0][1]).toMatchObject({ audience: 'SEGMENT', segmentId: 's1' });
  });
});

describe('Reports', () => {
  it('shows the sales report with totals and exports it', async () => {
    renderPage(<Reports />);
    expect(await screen.findByText('1 Nov 2026')).toBeInTheDocument();
    expect(screen.getAllByText('$229.00').length).toBeGreaterThan(1);
    expect(screen.getByText('Total')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Export Excel' }));
    await waitFor(() => expect(download).toHaveBeenCalled());
    expect(download.mock.calls[0][0]).toBe('/admin/reports/sales/export');
    expect(download.mock.calls[0][1]).toMatchObject({ format: 'xlsx', granularity: 'DAY', outletId: '' });
  });
});
