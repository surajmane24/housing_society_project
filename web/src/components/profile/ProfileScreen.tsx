'use client';

import { ApiError, describeError, useLogout, useLogoutAll, useMe } from '@hsp/shared/api';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { broadcastLogout, useAuth, useHspClient } from '@/app/providers';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { EmailConfirmSection } from '@/components/profile/EmailConfirmSection';
import { ProfileEditForm } from '@/components/profile/ProfileEditForm';
import { FormAlert } from '@/components/form/FormAlert';
import { NotificationSettingsSection } from '@/components/notifications/NotificationSettingsSection';
import { TestMessageSection } from '@/components/notifications/TestMessageSection';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

function Row({ label, value, testId }: { label: string; value: string; testId?: string }) {
  return (
    <div>
      <dt className="text-muted-foreground text-sm">{label}</dt>
      <dd className="font-medium" data-testid={testId}>
        {value}
      </dd>
    </div>
  );
}

/** S-8: view and edit the own data, log out, log out of all devices (AC-2.4, 2.5, 7.1, 7.2). */
export function ProfileScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const { session } = useAuth();
  const me = useMe(client).data;
  const logout = useLogout(client, session);
  const logoutAll = useLogoutAll(client, session);
  const [editing, setEditing] = useState(false);
  if (!me) return null;

  const end = (action: typeof logout) => {
    // mutateAsync, not the callbacks of mutate(): the page is already gone when the session ends, and callbacks of a
    // component that left the screen are not called
    action.mutateAsync().then(
      () => {
        broadcastLogout();
        // replace, not push: the Back button must not return to a page with personal data (AC-2.4)
        window.location.replace('/login');
      },
      () => undefined, // the error is shown from action.error
    );
  };
  const failure = logout.error ?? logoutAll.error;
  const busy = logout.isPending || logoutAll.isPending;

  return (
    <section className="flex flex-col gap-6">
      <h1 className="text-2xl font-semibold">{t('profile.title')}</h1>
      <Card>
        <CardContent>
          <dl className="grid gap-4 sm:grid-cols-2">
            <Row label={t('profile.name')} value={me.name} testId="profile-name" />
            <Row label={t('profile.mobile')} value={me.mobile} testId="profile-mobile" />
            <div>
              <dt className="text-muted-foreground text-sm">{t('profile.email')}</dt>
              <dd className="flex flex-wrap items-center gap-x-3 gap-y-1">
                <span className="font-medium break-all" data-testid="profile-email">
                  {me.email ?? t('profile.emailEmpty')}
                </span>
                {/* F-025 AC-8.1: it cannot be typed over here */}
                <Link
                  href="/profile/email"
                  aria-label={t('changeEmail.title')}
                  className="text-sm underline underline-offset-4"
                >
                  {t('changeEmail.change')}
                </Link>
              </dd>
            </div>
            <Row
              label={t('profile.language')}
              value={me.language === 'en' ? 'English' : me.language === 'hi' ? 'हिन्दी' : 'मराठी'}
            />
            <Row label={t('profile.society')} value={me.society.name} />
            {me.flatLabels.length > 0 && <Row label={t('profile.flat')} value={me.flatLabels.join(', ')} />}
            <Row label={t('profile.roles')} value={me.roles.map((r) => t(`roles.${r}`)).join(', ')} />
            <div>
              <dt className="text-muted-foreground text-sm">{t('profile.status')}</dt>
              <dd>
                <Badge>{t(`member.status.${me.status}`)}</Badge>
              </dd>
            </div>
          </dl>
        </CardContent>
      </Card>

      <EmailConfirmSection key={me.email} me={me} />
      {failure && (
        <FormAlert>
          {failure instanceof ApiError && failure.isNetworkError
            ? t('profile.logoutFailed')
            : describeError(failure, t)}
        </FormAlert>
      )}
      {editing ? (
        <ProfileEditForm me={me} onDone={() => setEditing(false)} />
      ) : (
        <Button variant="outline" className="w-fit" onClick={() => setEditing(true)}>
          {t('profile.edit')}
        </Button>
      )}
      <NotificationSettingsSection>
        <TestMessageSection />
      </NotificationSettingsSection>
      <div className="flex flex-col gap-3 sm:flex-row">
        {me.email ? (
          <Button variant="outline" disabled={busy} onClick={() => end(logout)}>
            {logout.isPending ? t('profile.loggingOut') : t('profile.logout')}
          </Button>
        ) : (
          // F-025 AC-7.3: without an address there is no way back in
          <ConfirmDialog
            trigger={
              <Button variant="outline" disabled={busy}>
                {logout.isPending ? t('profile.loggingOut') : t('profile.logout')}
              </Button>
            }
            title={t('profile.logoutNoEmailTitle')}
            description={t('profile.logoutNoEmailText')}
            confirmLabel={t('profile.logout')}
            cancelLabel={t('common.cancel')}
            onConfirm={() => end(logout)}
          />
        )}
        <ConfirmDialog
          trigger={
            <Button variant="outline" disabled={busy}>
              {t('profile.logoutAll')}
            </Button>
          }
          title={me.email ? t('profile.logoutAllConfirmTitle') : t('profile.logoutNoEmailTitle')}
          description={me.email ? t('profile.logoutAllConfirmText') : t('profile.logoutNoEmailText')}
          confirmLabel={t('profile.logoutAll')}
          cancelLabel={t('common.cancel')}
          onConfirm={() => end(logoutAll)}
        />
      </div>
      <p className="text-muted-foreground text-sm">{t('profile.logoutAllHint')}</p>
      <Link href="/status" className="w-fit text-sm underline underline-offset-4">
        {t('profile.systemStatus')}
      </Link>
    </section>
  );
}
