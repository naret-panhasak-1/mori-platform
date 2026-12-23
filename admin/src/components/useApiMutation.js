import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useNotify } from './Notify.jsx';
import { errorMessage } from '../utils/format.js';

/**
 * Wraps useMutation: shows API errors, optional success message, and refreshes the listed query keys.
 * Example: useApiMutation((v) => post('/x', v), { invalidate: [['xs']], success: 'Saved' })
 */
export default function useApiMutation(mutationFn, { invalidate = [], success, onSuccess } = {}) {
  const queryClient = useQueryClient();
  const notify = useNotify();
  return useMutation({
    mutationFn,
    onSuccess: (data, variables) => {
      invalidate.forEach((queryKey) => queryClient.invalidateQueries({ queryKey }));
      if (success) notify.success(success);
      if (onSuccess) onSuccess(data, variables);
    },
    onError: (error) => notify.error(errorMessage(error)),
  });
}
