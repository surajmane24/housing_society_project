'use client';

import {
  ApiError,
  describeError,
  useExpenseSettings,
  useMe,
  useSaveExpenseSettings,
  type ExpenseSettings,
  describeFailedRead,
} from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/** S-49: "Expenses need approval by a second person" (F-007 US-5). A Treasurer sees it and cannot change it. */
export function ExpenseSettingsScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const settings = useExpenseSettings(client);
  return (
    <section className="flex flex-col items-start gap-4">
      <h1 className="text-2xl font-semibold">{t('expenses.settings.title')}</h1>
      {settings.data && me ? (
        <ApprovalForm settings={settings.data} canChange={hasPermission(me.permissions, 'EXPENSE_SETTINGS_MANAGE')} />
      ) : settings.isError ? (
        <FormAlert>{describeFailedRead(settings.error, t, t('expenses.settings.loadFailed'))}</FormAlert>
      ) : (
        <p className="text-muted-foreground">{t('common.loading')}</p>
      )}
      <Link href="/expenses" className={buttonVariants({ variant: 'outline' })}>
        {t('expenses.details.back')}
      </Link>
    </section>
  );
}

function ApprovalForm({ settings, canChange }: { settings: ExpenseSettings; canChange: boolean }) {
  const { t } = useTranslation();
  const save = useSaveExpenseSettings(useHspClient());
  /** What the person chose and has not saved; null shows the value of the server. */
  const [choice, setChoice] = useState<boolean | null>(null);
  const on = choice ?? settings.approvalRequired;

  const submit = () =>
    save.mutate(
      { approvalRequired: on, ...(settings.version === undefined ? {} : { version: settings.version }) },
      { onSettled: () => setChoice(null) },
    );
  const conflict = save.error instanceof ApiError && save.error.code === 'CONCURRENT_MODIFICATION';

  return (
    <form
      className="w-full"
      noValidate
      onSubmit={(e) => {
        e.preventDefault();
        submit();
      }}
    >
      <Card>
        <CardContent className="flex flex-col items-start gap-4 pt-6">
          <div className="flex items-center gap-2">
            <input
              id="approval-required"
              type="checkbox"
              className="size-4 shrink-0"
              checked={on}
              disabled={!canChange || save.isPending}
              aria-describedby="approval-hint"
              onChange={(e) => {
                save.reset();
                setChoice(e.target.checked);
              }}
            />
            <label htmlFor="approval-required" className="text-sm font-medium">
              {t('expenses.settings.approval')}
            </label>
          </div>
          <p id="approval-hint" className="text-muted-foreground text-sm">
            {t('expenses.settings.approvalHint')} {t('expenses.settings.keeps')}
          </p>
          <p className="text-sm" data-testid="approvers">
            {t('expenses.settings.approvers', { count: settings.approvers })}
            {settings.approvers < 2 && !settings.approvalRequired && ` · ${t('expenses.settings.needsTwo')}`}
          </p>
          {save.isSuccess && <FormAlert tone="info">{t('expenses.settings.saved')}</FormAlert>}
          {save.isError && (
            <FormAlert>{conflict ? t('expenses.settings.conflict') : describeError(save.error, t)}</FormAlert>
          )}
          {canChange ? (
            <Button type="submit" disabled={save.isPending || on === settings.approvalRequired}>
              {save.isPending ? t('expenses.settings.saving') : t('common.save')}
            </Button>
          ) : (
            <p className="text-muted-foreground text-sm">{t('expenses.settings.readOnly')}</p>
          )}
        </CardContent>
      </Card>
    </form>
  );
}
