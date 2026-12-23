import { useRef, useState } from 'react';
import { Controller } from 'react-hook-form';
import { Box, Button, CircularProgress, Stack, TextField } from '@mui/material';
import { uploadImage } from '../api/client.js';
import { errorMessage } from '../utils/format.js';
import { useNotify } from './Notify.jsx';

/**
 * Image field: choose a file to upload it (the field is then filled with its public URL), or paste a URL.
 * folder: products | banners | promotions
 */
export default function ImageInput({ control, name, label, folder }) {
  const notify = useNotify();
  const fileInput = useRef(null);
  const [uploading, setUploading] = useState(false);

  return (
    <Controller
      name={name}
      control={control}
      render={({ field, fieldState }) => {
        const onFile = async (event) => {
          const file = event.target.files?.[0];
          event.target.value = '';
          if (!file) return;
          setUploading(true);
          try {
            field.onChange(await uploadImage(folder, file));
          } catch (error) {
            notify.error(errorMessage(error));
          } finally {
            setUploading(false);
          }
        };
        return (
          <Stack spacing={1}>
            <Stack direction="row" spacing={1} alignItems="flex-start">
              <TextField
                {...field}
                value={field.value ?? ''}
                label={label}
                size="small"
                fullWidth
                error={Boolean(fieldState.error)}
                helperText={fieldState.error?.message ?? 'Upload a JPEG, PNG or WebP image (up to 4 MB) or paste a URL'}
              />
              <Button variant="outlined" onClick={() => fileInput.current?.click()} disabled={uploading} sx={{ whiteSpace: 'nowrap', minWidth: 110 }}>
                {uploading ? <CircularProgress size={20} /> : 'Upload'}
              </Button>
              <input ref={fileInput} type="file" accept="image/jpeg,image/png,image/webp" hidden data-testid="image-file" onChange={onFile} />
            </Stack>
            {field.value ? (
              <Box component="img" src={field.value} alt="" sx={{ maxHeight: 120, maxWidth: '100%', objectFit: 'contain', alignSelf: 'flex-start', borderRadius: 1 }} />
            ) : null}
          </Stack>
        );
      }}
    />
  );
}
