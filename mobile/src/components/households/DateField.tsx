import { useTranslation } from 'react-i18next';
import { TextField } from '@/components/form/TextField';

/** A business date as `yyyy-mm-dd` (design 5.3). The phone has no date picker in the app yet; the shared rule checks the value. */
export function DateField({
  testID,
  label,
  value,
  onChange,
  error,
}: {
  testID: string;
  label: string;
  value: string;
  onChange: (value: string) => void;
  error?: string | undefined;
}) {
  const { t } = useTranslation();
  return (
    <TextField
      testID={testID}
      label={label}
      value={value}
      onChangeText={onChange}
      placeholder={t('households.form.datePlaceholder')}
      keyboardType="numbers-and-punctuation"
      autoCapitalize="none"
      maxLength={10}
      error={error}
    />
  );
}
