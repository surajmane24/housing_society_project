'use client';

import {
  ApiError,
  POLICE_VERIFICATIONS,
  describeError,
  fieldErrorTexts,
  useCorrectDates,
  useEndLink,
  useFlatHistory,
  useMakePrimary,
  useRemoveLink,
  useUpdateTenancy,
  type FlatDetails,
  type LinkView,
  describeFailedRead,
} from '@hsp/shared/api';
import { formatDate, formatDateOnly, formatMovedIn } from '@hsp/shared/format';
import { endSchema, linkDatesSchema } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import Link from 'next/link';
import { useState, type ReactNode } from 'react';
import { useForm, type Resolver } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { AccessLossSummary } from '@/components/households/AccessLossSummary';
import { DateField } from '@/components/households/DateField';
import { Badge } from '@/components/ui/badge';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

type PanelValues = { date: string; movedInOn: string; movedOutOn: string };
type Panel = { kind: 'end' | 'dates'; link: LinkView } | { kind: 'agreement' } | null;

/**
 * S-13: the owner household, the tenant household with the agreement, and the past residents of a flat (design 6.2). The buttons
 * need RESIDENTS_MANAGE; everybody who may see flats sees the lists (the full number only with PEOPLE_VIEW_MOBILE).
 */
export function HouseholdsSection({ flat, canManage }: { flat: FlatDetails; canManage: boolean }) {
  const { t } = useTranslation();
  const [panel, setPanel] = useState<Panel>(null);
  const close = () => setPanel(null);
  const base = `/flats/${flat.id}`;
  const add = (href: string, label: string) => (
    <Link href={`${base}${href}`} className={buttonVariants({ variant: 'outline', size: 'sm' })}>
      {label}
    </Link>
  );
  const tenancy = flat.tenantHousehold;
  return (
    <div className="flex flex-col gap-4">
      <Household
        title={t('households.owners')}
        testId="owner-household"
        flat={flat}
        members={flat.ownerHousehold.members}
        canManage={canManage}
        panel={panel}
        setPanel={setPanel}
        empty={t('households.noOwner')}
        actions={
          canManage && (
            <>
              {add('/owners/new', t('households.actions.addOwner'))}
              {flat.ownerHousehold.members.length > 0 && add('/transfer', t('households.actions.transfer'))}
              {flat.ownerHousehold.members.length > 0 && add('/family/new', t('households.actions.addFamily'))}
            </>
          )
        }
      />
      <Household
        title={t('households.tenants')}
        testId="tenant-household"
        flat={flat}
        members={tenancy?.members ?? []}
        canManage={canManage}
        panel={panel}
        setPanel={setPanel}
        empty={t('households.noTenancy')}
        actions={
          canManage && (
            <>
              {!tenancy && add('/tenancy/new', t('households.actions.startTenancy'))}
              {tenancy && add('/tenancy/tenants/new', t('households.actions.addCoTenant'))}
              {tenancy && add('/move-out', t('households.actions.moveOut'))}
              {tenancy && add('/family/new', t('households.actions.addFamily'))}
              {tenancy && (
                <Button size="sm" variant="outline" onClick={() => setPanel({ kind: 'agreement' })}>
                  {t('households.actions.editAgreement')}
                </Button>
              )}
            </>
          )
        }
        extra={
          tenancy && (
            <dl className="mb-3 grid gap-2 text-sm sm:grid-cols-3" data-testid="tenancy-facts">
              <div>
                <dt className="text-muted-foreground">{t('households.tenancy.agreement')}</dt>
                <dd className="flex flex-wrap items-center gap-2">
                  {tenancy.agreementStart && tenancy.agreementEnd
                    ? t('households.tenancy.agreementPeriod', {
                        from: formatDateOnly(tenancy.agreementStart),
                        to: formatDateOnly(tenancy.agreementEnd),
                      })
                    : t('households.tenancy.agreementNone')}
                  {tenancy.agreementExpired && <Badge variant="destructive">{t('flats.agreementExpired')}</Badge>}
                </dd>
              </div>
              <div>
                <dt className="text-muted-foreground">{t('households.tenancy.policeVerification')}</dt>
                <dd>
                  {t(`households.police.${tenancy.policeVerification}`)}
                  {tenancy.policeVerifiedOn
                    ? ` · ${t('households.tenancy.verifiedOn', { date: formatDateOnly(tenancy.policeVerifiedOn) })}`
                    : ''}
                </dd>
              </div>
              <div>
                <dt className="text-muted-foreground">{t('households.tenancy.movedIn', { date: '' }).trim()}</dt>
                <dd>{formatDateOnly(tenancy.movedInOn)}</dd>
              </div>
            </dl>
          )
        }
      />
      {panel?.kind === 'agreement' && tenancy && <AgreementPanel flat={flat} onDone={close} />}
      {panel && panel.kind !== 'agreement' && (
        <LinkPanel key={`${panel.kind}-${panel.link.linkId}`} flat={flat} panel={panel} onDone={close} />
      )}
      <History flat={flat} canManage={canManage} setPanel={setPanel} />
    </div>
  );
}

function Household({
  title,
  testId,
  flat,
  members,
  canManage,
  setPanel,
  empty,
  actions,
  extra,
}: {
  title: string;
  testId: string;
  flat: FlatDetails;
  members: LinkView[];
  canManage: boolean;
  panel: Panel;
  setPanel: (p: Panel) => void;
  empty: string;
  actions: ReactNode;
  extra?: ReactNode;
}) {
  return (
    <Card data-testid={testId}>
      <CardContent>
        <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
          <h2 className="text-lg font-semibold">{title}</h2>
          <div className="flex flex-wrap gap-2">{actions}</div>
        </div>
        {extra}
        {members.length === 0 ? (
          <p className="text-muted-foreground text-sm">{empty}</p>
        ) : (
          <ul className="divide-y">
            {members.map((m) => (
              <MemberRow key={m.linkId} flat={flat} link={m} canManage={canManage} setPanel={setPanel} />
            ))}
          </ul>
        )}
      </CardContent>
    </Card>
  );
}

function MemberRow({
  flat,
  link,
  canManage,
  setPanel,
}: {
  flat: FlatDetails;
  link: LinkView;
  canManage: boolean;
  setPanel: (p: Panel) => void;
}) {
  const { t } = useTranslation();
  const client = useHspClient();
  const primary = useMakePrimary(client, flat.id);
  const remove = useRemoveLink(client, flat.id);
  const [failure, setFailure] = useState<unknown>(null);
  const run = (action: Promise<unknown>) => {
    setFailure(null);
    action.then(undefined, setFailure);
  };
  return (
    <li className="flex flex-col gap-2 py-3" data-testid={`member-${link.linkId}`}>
      <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
        <Link href={`/people/${link.memberId}`} className="font-medium underline-offset-4 hover:underline">
          {link.name}
        </Link>
        {link.primary && <Badge>{t('households.primary')}</Badge>}
        <span className="text-sm">
          {link.relation === 'FAMILY' && link.familyRelation
            ? t(`households.familyRelation.${link.familyRelation}`)
            : t(`households.relation.${link.relation}`)}
        </span>
        <span className="text-muted-foreground text-sm whitespace-nowrap">{link.mobile ?? link.maskedMobile}</span>
        <span className="text-muted-foreground text-sm">{formatMovedIn(link, t('households.before'))}</span>
        {link.addedByName && (
          <span className="text-muted-foreground text-sm" data-testid="added-by">
            {t('households.addedBy', { name: link.addedByName, date: formatDate(link.addedOn) })}
          </span>
        )}
      </div>
      {canManage && (
        <div className="flex flex-wrap gap-2">
          <Button
            size="sm"
            variant="outline"
            aria-label={`${t('households.actions.end')} ${link.name}`}
            onClick={() => setPanel({ kind: 'end', link })}
          >
            {t('households.actions.end')}
          </Button>
          {!link.primary && link.relation !== 'FAMILY' && (
            <Button
              size="sm"
              variant="outline"
              aria-label={`${t('households.actions.makePrimary')} ${link.name}`}
              disabled={primary.isPending}
              onClick={() => run(primary.mutateAsync({ linkId: link.linkId, version: link.version }))}
            >
              {t('households.actions.makePrimary')}
            </Button>
          )}
          <Button
            size="sm"
            variant="outline"
            aria-label={`${t('households.actions.correctDates')} ${link.name}`}
            onClick={() => setPanel({ kind: 'dates', link })}
          >
            {t('households.actions.correctDates')}
          </Button>
          <ConfirmDialog
            trigger={
              <Button
                size="sm"
                variant="outline"
                aria-label={`${t('households.actions.removeByMistake')} ${link.name}`}
              >
                {t('households.actions.removeByMistake')}
              </Button>
            }
            title={t('households.removeTitle', { name: link.name, label: flat.label })}
            description={t('households.removeText')}
            confirmLabel={t('households.removeConfirm')}
            cancelLabel={t('common.cancel')}
            onConfirm={() => run(remove.mutateAsync({ linkId: link.linkId, version: link.version }))}
          />
        </div>
      )}
      {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
    </li>
  );
}

/** Ending one person (the end date and who loses access) or correcting his dates, under the lists. */
function LinkPanel({
  flat,
  panel,
  onDone,
}: {
  flat: FlatDetails;
  panel: { kind: 'end' | 'dates'; link: LinkView };
  onDone: () => void;
}) {
  const { t } = useTranslation();
  const client = useHspClient();
  const end = useEndLink(client, flat.id);
  const correct = useCorrectDates(client, flat.id);
  const link = panel.link;
  const [failure, setFailure] = useState<string | null>(null);
  const isEnd = panel.kind === 'end';
  const form = useForm<PanelValues>({
    resolver: zodResolver(isEnd ? endSchema() : linkDatesSchema()) as unknown as Resolver<PanelValues>,
    defaultValues: { date: '', movedInOn: link.movedInOn ?? '', movedOutOn: link.movedOutOn ?? '' },
  });
  const e = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);
  const submit = form.handleSubmit(async (v) => {
    setFailure(null);
    try {
      if (isEnd) await end.mutateAsync({ linkId: link.linkId, date: v.date, version: link.version });
      else
        await correct.mutateAsync({
          linkId: link.linkId,
          movedInOn: v.movedInOn,
          ...(v.movedOutOn ? { movedOutOn: v.movedOutOn } : {}),
          version: link.version,
        });
      onDone();
    } catch (error) {
      const found = fieldErrorTexts(error, t);
      const fields = ['date', 'movedInOn', 'movedOutOn'] as const;
      const shown = fields.filter((f) => found[f]);
      shown.forEach((f) => form.setError(f, { message: found[f] as string }));
      if (shown.length === 0) setFailure(describeError(error, t));
    }
  });
  return (
    <Card>
      <CardContent>
        <form
          onSubmit={submit}
          noValidate
          className="flex flex-col gap-4"
          aria-label={
            isEnd
              ? t('households.form.endTitle', { name: link.name })
              : t('households.form.datesTitle', { name: link.name })
          }
        >
          <h2 className="text-lg font-semibold">
            {isEnd
              ? t('households.form.endTitle', { name: link.name })
              : t('households.form.datesTitle', { name: link.name })}
          </h2>
          {isEnd ? (
            <>
              <DateField
                id="end-date"
                label={t('households.form.endDate')}
                error={msg(e.date?.message)}
                {...form.register('date')}
              />
              <AccessLossSummary flatId={flat.id} input={{ scope: 'LINK', linkId: link.linkId }} />
            </>
          ) : (
            <div className="grid gap-4 sm:grid-cols-2">
              <DateField
                id="moved-in-date"
                label={t('households.form.movedInOn')}
                error={msg(e.movedInOn?.message)}
                {...form.register('movedInOn')}
              />
              {link.movedOutOn !== undefined && (
                <DateField
                  id="moved-out-date"
                  label={t('households.form.movedOutOn')}
                  error={msg(e.movedOutOn?.message)}
                  {...form.register('movedOutOn')}
                />
              )}
            </div>
          )}
          {failure && <FormAlert>{failure}</FormAlert>}
          <div className="flex gap-3">
            <Button type="submit" disabled={form.formState.isSubmitting}>
              {isEnd ? t('households.form.confirm') : t('households.form.save')}
            </Button>
            <Button type="button" variant="outline" onClick={onDone}>
              {t('households.form.cancel')}
            </Button>
          </div>
        </form>
      </CardContent>
    </Card>
  );
}

/** AC-6.4: the agreement dates and the police verification of the current tenancy. */
function AgreementPanel({ flat, onDone }: { flat: FlatDetails; onDone: () => void }) {
  const { t } = useTranslation();
  const tenancy = flat.tenantHousehold!;
  const update = useUpdateTenancy(useHspClient(), flat.id, tenancy.tenancyId);
  const [failure, setFailure] = useState<string | null>(null);
  const form = useForm({
    defaultValues: {
      agreementStart: tenancy.agreementStart ?? '',
      agreementEnd: tenancy.agreementEnd ?? '',
      policeVerification: tenancy.policeVerification as string,
      policeVerifiedOn: tenancy.policeVerifiedOn ?? '',
    },
  });
  const submit = form.handleSubmit(async (v) => {
    setFailure(null);
    try {
      await update.mutateAsync({
        policeVerification: v.policeVerification as (typeof POLICE_VERIFICATIONS)[number],
        ...(v.agreementStart ? { agreementStart: v.agreementStart } : {}),
        ...(v.agreementEnd ? { agreementEnd: v.agreementEnd } : {}),
        ...(v.policeVerifiedOn ? { policeVerifiedOn: v.policeVerifiedOn } : {}),
        version: tenancy.version,
      });
      onDone();
    } catch (error) {
      setFailure(describeError(error, t));
    }
  });
  return (
    <Card>
      <CardContent>
        <form
          onSubmit={submit}
          noValidate
          className="flex flex-col gap-4"
          aria-label={t('households.actions.editAgreement')}
        >
          <h2 className="text-lg font-semibold">{t('households.actions.editAgreement')}</h2>
          <div className="grid gap-4 sm:grid-cols-2">
            <DateField id="ag-start" label={t('households.form.agreementStart')} {...form.register('agreementStart')} />
            <DateField id="ag-end" label={t('households.form.agreementEnd')} {...form.register('agreementEnd')} />
            <FormField id="ag-police" label={t('households.form.policeVerification')}>
              {(p) => (
                <NativeSelect {...p} {...form.register('policeVerification')}>
                  {POLICE_VERIFICATIONS.map((v) => (
                    <option key={v} value={v}>
                      {t(`households.police.${v}`)}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
            <DateField
              id="ag-police-on"
              label={t('households.form.policeVerifiedOn')}
              {...form.register('policeVerifiedOn')}
            />
          </div>
          {failure && <FormAlert>{failure}</FormAlert>}
          <div className="flex gap-3">
            <Button type="submit" disabled={form.formState.isSubmitting}>
              {t('households.form.save')}
            </Button>
            <Button type="button" variant="outline" onClick={onDone}>
              {t('households.form.cancel')}
            </Button>
          </div>
        </form>
      </CardContent>
    </Card>
  );
}

/** AC-8.1: the people who lived here before, newest first. */
function History({
  flat,
  canManage,
  setPanel,
}: {
  flat: FlatDetails;
  canManage: boolean;
  setPanel: (p: Panel) => void;
}) {
  const { t } = useTranslation();
  const client = useHspClient();
  const [page, setPage] = useState(0);
  const history = useFlatHistory(client, flat.id, page, flat.hasHistory);
  if (!flat.hasHistory) return null;
  const items = history.data?.items ?? [];
  const total = history.data?.totalItems ?? 0;
  const size = history.data?.size ?? 10;
  return (
    <Card data-testid="flat-history">
      <CardContent>
        <h2 className="mb-3 text-lg font-semibold">{t('households.history')}</h2>
        {history.isPending && <p className="text-muted-foreground text-sm">{t('common.loading')}</p>}
        {history.error instanceof ApiError && (
          <FormAlert>{describeFailedRead(history.error, t, t('households.loadHistoryFailed'))}</FormAlert>
        )}
        {history.data && items.length === 0 && (
          <p className="text-muted-foreground text-sm">{t('households.noHistory')}</p>
        )}
        <ul className="divide-y">
          {items.map((l) => (
            <li key={l.linkId} className="flex flex-col gap-1 py-3">
              <div className="flex flex-wrap items-baseline gap-x-3">
                <Link href={`/people/${l.memberId}`} className="font-medium underline-offset-4 hover:underline">
                  {l.name}
                </Link>
                <span className="text-sm">{t(`households.relation.${l.relation}`)}</span>
                <span className="text-muted-foreground text-sm">
                  {formatMovedIn(l, t('households.before'))} → {l.movedOutOn ? formatDateOnly(l.movedOutOn) : ''}
                </span>
                {l.endReason && <Badge variant="secondary">{t(`households.endReason.${l.endReason}`)}</Badge>}
              </div>
              {canManage && (
                <div>
                  <Button
                    size="sm"
                    variant="outline"
                    aria-label={`${t('households.actions.correctDates')} ${l.name}`}
                    onClick={() => setPanel({ kind: 'dates', link: l })}
                  >
                    {t('households.actions.correctDates')}
                  </Button>
                </div>
              )}
            </li>
          ))}
        </ul>
        {total > size && (
          <div className="mt-3 flex gap-3">
            <Button size="sm" variant="outline" disabled={page === 0} onClick={() => setPage(page - 1)}>
              {t('common.previous')}
            </Button>
            <Button size="sm" variant="outline" disabled={(page + 1) * size >= total} onClick={() => setPage(page + 1)}>
              {t('common.next')}
            </Button>
          </div>
        )}
      </CardContent>
    </Card>
  );
}
