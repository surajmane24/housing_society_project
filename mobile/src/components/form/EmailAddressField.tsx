import type { ComponentProps } from 'react';
import { useTranslation } from 'react-i18next';
import { TextField } from '@/components/form/TextField';

type Props = Omit<ComponentProps<typeof TextField>, 'label' | 'hint' | 'keyboardType' | 'autoCapitalize'> & {
  /** `resident`: a head of a household types it for a family member, so the form says what a shared mailbox means (F-025 E-4). */
  audience?: 'committee' | 'resident';
};

/** The address where the login codes of a NEW person go (F-025 AC-6.1 to 6.3), with the keyboard for addresses (AC-15.5): the twin of the web field. */
export function EmailAddressField({ audience = 'committee', ...input }: Props) {
  const { t } = useTranslation();
  const hint = t('loginEmail.hint');
  return (
    <TextField
      label={t('loginEmail.label')}
      hint={audience === 'resident' ? `${hint} ${t('loginEmail.mailboxOther')}` : hint}
      keyboardType="email-address"
      autoCapitalize="none"
      autoCorrect={false}
      {...input}
    />
  );
}
