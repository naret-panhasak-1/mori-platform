import { zodResolver } from '@hookform/resolvers/zod';
import { useForm } from 'react-hook-form';

export default function useZodForm(schema, defaultValues) {
  return useForm({ resolver: zodResolver(schema), defaultValues });
}
