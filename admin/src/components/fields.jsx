import { Controller } from 'react-hook-form';
import { Autocomplete, FormControlLabel, MenuItem, Switch, TextField } from '@mui/material';

export function TextInput({ control, name, label, type = 'text', helper, ...rest }) {
  const isDate = type === 'datetime-local' || type === 'date';
  return (
    <Controller
      name={name}
      control={control}
      render={({ field, fieldState }) => (
        <TextField
          {...field}
          value={field.value ?? ''}
          label={label}
          type={type}
          size="small"
          fullWidth
          error={Boolean(fieldState.error)}
          helperText={fieldState.error?.message ?? helper}
          slotProps={isDate ? { inputLabel: { shrink: true } } : undefined}
          {...rest}
        />
      )}
    />
  );
}

/** options: [{ value, label }] */
export function SelectInput({ control, name, label, options, allowEmpty = false, ...rest }) {
  return (
    <Controller
      name={name}
      control={control}
      render={({ field, fieldState }) => (
        <TextField
          {...field}
          value={field.value ?? ''}
          select
          label={label}
          size="small"
          fullWidth
          error={Boolean(fieldState.error)}
          helperText={fieldState.error?.message}
          {...rest}
        >
          {allowEmpty && (
            <MenuItem value="">
              <em>None</em>
            </MenuItem>
          )}
          {options.map((o) => (
            <MenuItem key={o.value} value={o.value}>
              {o.label}
            </MenuItem>
          ))}
        </TextField>
      )}
    />
  );
}

export function SwitchInput({ control, name, label }) {
  return (
    <Controller
      name={name}
      control={control}
      render={({ field }) => (
        <FormControlLabel control={<Switch checked={Boolean(field.value)} onChange={(e) => field.onChange(e.target.checked)} />} label={label} />
      )}
    />
  );
}

/** Stores an array of option values. options: [{ value, label }] */
export function MultiSelectInput({ control, name, label, options, helper }) {
  return (
    <Controller
      name={name}
      control={control}
      render={({ field, fieldState }) => (
        <Autocomplete
          multiple
          size="small"
          options={options}
          getOptionLabel={(o) => o.label}
          isOptionEqualToValue={(a, b) => a.value === b.value}
          value={options.filter((o) => (field.value ?? []).includes(o.value))}
          onChange={(_, selected) => field.onChange(selected.map((o) => o.value))}
          renderInput={(params) => (
            <TextField {...params} label={label} error={Boolean(fieldState.error)} helperText={fieldState.error?.message ?? helper} />
          )}
        />
      )}
    />
  );
}
