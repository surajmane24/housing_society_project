import type { ComponentProps } from 'react';
import { useTranslation } from 'react-i18next';
import { TextField } from '@/components/form/TextField';

type Props = Omit<ComponentProps<typeof TextField>, 'label' | 'hint' | 'keyboardType' | 'autoCapitalize'> & {
  /** Who types it, as on the web: `committee` for somebody else, `resident` for a family member (F-025 E-4), `self` for the own login (AC-11.8). */
  audience?: 'committee' | 'resident' | 'self';
  /** Another label than "E-mail address". */
  label?: string;
};

/** The address where the login codes of a person go (F-025 AC-6.1 to 6.3, S-62), with the keyboard for addresses (AC-15.5): the twin of the web field. */
export function EmailAddressField({ audience = 'committee', label, ...input }: Props) {
  const { t } = useTranslation();
  const hint = {
    committee: t('loginEmail.hint'),
    resident: `${t('loginEmail.hint')} ${t('loginEmail.mailboxOther')}`,
    self: t('loginEmail.mailboxSelf'),
  }[audience];
  return (
    <TextField
      label={label ?? t('loginEmail.label')}
      hint={hint}
      keyboardType="email-address"
      autoCapitalize="none"
      autoCorrect={false}
      {...input}
    />
  );
}
