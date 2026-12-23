import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('../api/client.js', () => ({ post: vi.fn() }));

import { post } from '../api/client.js';
import PickupScanDialog, { RESULT_VIEW } from '../components/PickupScanDialog.jsx';

const order = {
  id: 'o1',
  orderNumber: 'MORI-0042',
  status: 'READY',
  items: [{ productName: 'Brown Sugar Milk Tea', quantity: 2, options: [{ name: 'Large' }] }],
};

function open(onCompleted = vi.fn()) {
  render(<PickupScanDialog open onClose={vi.fn()} onCompleted={onCompleted} />);
  return onCompleted;
}

function typeCode(value) {
  fireEvent.change(screen.getByLabelText('Pickup code'), { target: { value } });
  fireEvent.keyDown(screen.getByLabelText('Pickup code'), { key: 'Enter' });
}

describe('PickupScanDialog', () => {
  beforeEach(() => {
    vi.resetAllMocks();
  });

  it('shows the order for a typed code and completes it after confirmation', async () => {
    post.mockResolvedValueOnce({ result: 'READY_FOR_HANDOVER', order }).mockResolvedValueOnce({});
    const onCompleted = open();

    typeCode('MORI1.abc.def');
    expect(await screen.findByText('MORI-0042')).toBeInTheDocument();
    expect(screen.getByText('Ready to hand over.')).toBeInTheDocument();
    expect(post).toHaveBeenCalledWith('/kitchen/pickup/lookup', { code: 'MORI1.abc.def' });

    fireEvent.click(screen.getByRole('button', { name: 'Hand over and complete' }));
    await waitFor(() => expect(post).toHaveBeenCalledWith('/kitchen/orders/o1/status', { status: 'COMPLETED' }));
    expect(await screen.findByText(/handed over and completed/)).toBeInTheDocument();
    expect(onCompleted).toHaveBeenCalled();
  });

  it('does not offer a handover when the order is not ready', async () => {
    post.mockResolvedValueOnce({ result: 'NOT_READY', order: { ...order, status: 'PREPARING' } });
    open();

    typeCode('MORI1.abc.def');
    expect(await screen.findByText(RESULT_VIEW.NOT_READY.text)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Hand over and complete' })).not.toBeInTheDocument();
  });

  it('says so when the order was already collected', async () => {
    post.mockResolvedValueOnce({ result: 'ALREADY_COMPLETED', order: { ...order, status: 'COMPLETED' } });
    open();

    typeCode('MORI1.abc.def');
    expect(await screen.findByText(RESULT_VIEW.ALREADY_COMPLETED.text)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Hand over and complete' })).not.toBeInTheDocument();
  });

  it('shows the server message for an invalid code and lets staff try again', async () => {
    post.mockRejectedValueOnce({ response: { data: { message: 'This is not a valid MORI pickup code' } } });
    open();

    typeCode('garbage');
    expect(await screen.findByText('This is not a valid MORI pickup code')).toBeInTheDocument();
    expect(screen.getByLabelText('Pickup code')).toBeInTheDocument();
  });

  it('explains that the camera is unavailable and keeps the typed code path', () => {
    open();
    expect(screen.getByText(/camera is not available/i)).toBeInTheDocument();
    expect(screen.getByLabelText('Pickup code')).toBeInTheDocument();
  });
});
