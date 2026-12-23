import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('../api/client.js', () => ({ get: vi.fn(), post: vi.fn() }));
vi.mock('../realtime/useOrderStream.js', () => ({ default: vi.fn(() => 'connected') }));

import { get, post } from '../api/client.js';
import { NotifyProvider } from '../components/Notify.jsx';
import Kitchen from '../pages/Kitchen.jsx';

const outletId = 'outlet-1';

function order(id, number, status, extra = {}) {
  return {
    id,
    orderNumber: number,
    status,
    type: 'PICKUP',
    createdAt: new Date().toISOString(),
    paidAt: new Date().toISOString(),
    items: [{ productName: 'Brown Sugar Milk Tea', quantity: 2, options: [{ name: 'Large' }, { name: '50%' }] }],
    ...extra,
  };
}

function renderKitchen() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <NotifyProvider>
        <Kitchen />
      </NotifyProvider>
    </QueryClientProvider>,
  );
}

describe('Kitchen board', () => {
  beforeEach(() => {
    localStorage.clear();
    vi.clearAllMocks();
    get.mockImplementation(async (url) => {
      if (url === '/kitchen/outlets') return [{ id: outletId, name: 'MORI BKK1' }];
      if (url === '/kitchen/orders') {
        return [order('o1', 'M1001', 'PAID'), order('o2', 'M1002', 'PREPARING', { note: 'Less ice please', items: [{ productName: 'Brown Sugar Milk Tea', quantity: 2, note: 'Less ice please', options: [{ name: 'Large' }, { name: '50%' }] }] }), order('o3', 'M1003', 'READY')];
      }
      return [];
    });
    post.mockResolvedValue({});
  });

  it('puts each order in the column of its status', async () => {
    renderKitchen();
    const newColumn = await screen.findByTestId('column-PAID');
    expect(await within(newColumn).findByText('M1001')).toBeInTheDocument();
    expect(within(screen.getByTestId('column-PREPARING')).getByText('M1002')).toBeInTheDocument();
    expect(within(screen.getByTestId('column-READY')).getByText('M1003')).toBeInTheDocument();
    expect(within(screen.getByTestId('column-ACCEPTED')).getByText('No orders')).toBeInTheDocument();
  });

  it('shows items, options and customer notes', async () => {
    renderKitchen();
    const optionLines = await screen.findAllByText('Large · 50%');
    expect(optionLines).toHaveLength(3);
    expect(screen.getAllByText('2 × Brown Sugar Milk Tea')).toHaveLength(3);
    expect(screen.getByText('Note: Less ice please')).toBeInTheDocument();
  });

  it('accepting a new order calls the kitchen API', async () => {
    renderKitchen();
    const newColumn = await screen.findByTestId('column-PAID');
    fireEvent.click(await within(newColumn).findByRole('button', { name: 'Accept' }));
    await waitFor(() => expect(post).toHaveBeenCalledWith('/kitchen/orders/o1/status', { status: 'ACCEPTED' }));
  });

  it('asks for confirmation before rejecting an order', async () => {
    renderKitchen();
    const newColumn = await screen.findByTestId('column-PAID');
    fireEvent.click(await within(newColumn).findByRole('button', { name: 'Reject' }));
    expect(post).not.toHaveBeenCalled();
    fireEvent.click(await screen.findByRole('button', { name: 'Yes, cancel order' }));
    await waitFor(() => expect(post).toHaveBeenCalledWith('/kitchen/orders/o1/status', { status: 'CANCELLED' }));
  });

  it('filters by order number', async () => {
    renderKitchen();
    await screen.findByText('M1001');
    fireEvent.change(screen.getByLabelText('Find order number'), { target: { value: '1003' } });
    expect(screen.queryByText('M1001')).not.toBeInTheDocument();
    expect(screen.getByText('M1003')).toBeInTheDocument();
  });

  it('tells unassigned staff what to do', async () => {
    get.mockImplementation(async (url) => (url === '/kitchen/outlets' ? [] : []));
    renderKitchen();
    expect(await screen.findByText(/not assigned to any outlet/i)).toBeInTheDocument();
  });
});
