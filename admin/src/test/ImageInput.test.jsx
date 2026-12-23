import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { useForm } from 'react-hook-form';
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('../api/client.js', () => ({ uploadImage: vi.fn() }));

import { uploadImage } from '../api/client.js';
import ImageInput from '../components/ImageInput.jsx';
import { NotifyProvider } from '../components/Notify.jsx';

function Harness({ initial = '' }) {
  const { control } = useForm({ defaultValues: { imageUrl: initial } });
  return (
    <NotifyProvider>
      <ImageInput control={control} name="imageUrl" label="Image URL" folder="products" />
    </NotifyProvider>
  );
}

describe('ImageInput', () => {
  beforeEach(() => {
    vi.resetAllMocks();
  });

  it('fills the field with the uploaded image URL', async () => {
    uploadImage.mockResolvedValue('https://cdn.example.com/products/a.png');
    render(<Harness />);
    const file = new File(['x'], 'a.png', { type: 'image/png' });
    fireEvent.change(screen.getByTestId('image-file'), { target: { files: [file] } });
    await waitFor(() => expect(screen.getByLabelText('Image URL')).toHaveValue('https://cdn.example.com/products/a.png'));
    expect(uploadImage).toHaveBeenCalledWith('products', file);
  });

  it('shows the server message and keeps the old value when the upload fails', async () => {
    uploadImage.mockRejectedValue({ response: { data: { message: 'Use a JPEG, PNG or WebP image' } } });
    render(<Harness initial="https://old/x.png" />);
    fireEvent.change(screen.getByTestId('image-file'), { target: { files: [new File(['x'], 'a.gif', { type: 'image/gif' })] } });
    expect(await screen.findByText('Use a JPEG, PNG or WebP image')).toBeInTheDocument();
    expect(screen.getByLabelText('Image URL')).toHaveValue('https://old/x.png');
  });
});
