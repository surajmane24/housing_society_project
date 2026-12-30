'use client';

import type * as React from 'react';
import { useTranslation } from 'react-i18next';
import { TextField } from '@/components/form/TextField';

type Props = Omit<React.ComponentProps<typeof TextField>, 'label' | 'hint' | 'type' | 'autoComplete'> & {
  /**
   * Who types it: `committee` for somebody else; `resident`, a head of a household for a family member, so the form says what a shared mailbox means
   * (F-025 E-4); `self`, for the own login (AC-11.8), where the browser may offer the own address.
   */
  audience?: 'committee' | 'resident' | 'self';
  /** Another label than "E-mail address". */
  label?: string;
};

/** The address where the login codes of a person go (F-025 AC-6.1 to 6.3, S-62), with the keyboard for addresses (AC-15.5). */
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
      type="email"
      autoComplete={audience === 'self' ? 'email' : 'off'}
      autoCapitalize="none"
      {...input}
    />
  );
}
