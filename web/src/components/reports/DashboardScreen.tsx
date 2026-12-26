'use client';

import {
  useDashboardCollections,
  useDashboardComplaints,
  useDashboardIncomeExpenses,
  useMe,
  type DashboardCollections,
  type DashboardComplaints,
  type DashboardIncomeExpenses,
} from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { COMPLAINT_FIGURE_FILTERS, DASHBOARD_LINKS } from '@hsp/shared/constants';
import {
  formatDateTime,
  formatInr,
  formatMonth,
  periodDays,
  ratingAverageText,
  selectableMonths,
} from '@hsp/shared/format';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { CategoryTable } from '@/components/expenses/CategoryTable';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { Figure, FigureList } from '@/components/list/Figure';
import { Loaded } from '@/components/list/Loaded';
import { Card, CardContent } from '@/components/ui/card';
import { DuesFigures } from './DuesFigures';
import { closedHowText, leadsTo, signedAmount } from './reportTexts';

const LINKS = DASHBOARD_LINKS;

/**
 * S-59: the figures of the society (F-012 US-3 to US-7). Three parts, each with its own permission, request and failure. A part the person may not
 * see is not there and is not asked for. Every number comes from the server; this screen adds up nothing.
 */
export function DashboardScreen() {
  const { t } = useTranslation();
  const [months] = useState(() => selectableMonths());
  const [month, setMonth] = useState(months[0]!);
  return (
    <section className="flex flex-col gap-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <h1 className="text-2xl font-semibold">{t('dashboard.title')}</h1>
        <div className="w-full sm:w-56">
          <FormField id="dashboard-month" label={t('dashboard.month')}>
            {(p) => (
              <NativeSelect {...p} value={month} onChange={(e) => setMonth(e.target.value)}>
                {months.map((m) => (
                  <option key={m} value={m}>
                    {formatMonth(m)}
                  </option>
                ))}
              </NativeSelect>
            )}
          </FormField>
        </div>
      </div>
      <CollectionsPart month={month} />
      <IncomeExpensesPart month={month} />
      <ComplaintsPart month={month} />
    </section>
  );
}

/** Whether the person may see a part; false until his permissions are known. */
function useCan(permission: string): boolean {
  const me = useMe(useHspClient()).data;
  return me !== undefined && hasPermission(me.permissions, permission);
}

function Part({ name, title, children }: { name: string; title: string; children: ReactNode }) {
  return (
    <Card data-testid={`part-${name}`} role="region" aria-labelledby={`part-${name}`}>
      <CardContent className="flex flex-col gap-4 pt-6">
        <h2 id={`part-${name}`} className="text-lg font-semibold">
          {title}
        </h2>
        {children}
      </CardContent>
    </Card>
  );
}

const MonthHeading = ({ month }: { month: string }) => <h3 className="font-semibold">{formatMonth(month)}</h3>;

function CollectionsPart({ month }: { month: string }) {
  const { t } = useTranslation();
  const can = useCan('DUES_VIEW');
  const query = useDashboardCollections(useHspClient(), month, can);
  if (!can) return null;
  return (
    <Part name="collections" title={t('dashboard.collections.title')}>
      <Loaded query={query} failedText={t('dashboard.loadFailed')}>
        {(data) => <Collections data={data} />}
      </Loaded>
    </Part>
  );
}

function Collections({ data: { month, billed, received, dues, asOf } }: { data: DashboardCollections }) {
  const { t } = useTranslation();
  const days = periodDays({ kind: 'MONTH', value: month });
  const payments = received.count;
  return (
    <>
      <MonthHeading month={month} />
      <FigureList>
        {/* without BILLS_VIEW the server leaves it out: no line, never ₹0.00 */}
        {billed && (
          <>
            <Figure
              testId="billed"
              label={t('dashboard.collections.billed')}
              value={formatInr(billed.total)}
              link={leadsTo(LINKS.billed.to(days), 'billed', t)}
            />
            <Figure
              testId="billed-monthly"
              label={t('dashboard.collections.monthly')}
              value={formatInr(billed.monthly)}
              link={leadsTo(LINKS.billedMonthly.to(days), 'billedMonthly', t)}
            />
            <Figure
              testId="billed-one-time"
              label={t('dashboard.collections.oneTime')}
              value={formatInr(billed.oneTime)}
              link={leadsTo(LINKS.billedOneTime.to(days), 'billedOneTime', t)}
            />
            <Figure
              testId="outstanding"
              label={t('dashboard.collections.outstanding')}
              value={formatInr(billed.outstanding)}
              link={leadsTo(LINKS.outstanding.to(days), 'outstanding', t)}
            />
          </>
        )}
        <Figure
          testId="received"
          label={t('dashboard.collections.received')}
          value={formatInr(received.amount)}
          sub={
            payments === 1 ? t('dashboard.collections.paymentsOne') : t('dashboard.collections.payments', { payments })
          }
          link={leadsTo(LINKS.received.to(days), 'received', t)}
        />
      </FigureList>
      <DuesFigures dues={dues} asOf={asOf} />
    </>
  );
}

function IncomeExpensesPart({ month }: { month: string }) {
  const { t } = useTranslation();
  const can = useCan('EXPENSES_VIEW');
  const query = useDashboardIncomeExpenses(useHspClient(), month, can);
  if (!can) return null;
  return (
    <Part name="income" title={t('dashboard.income.title')}>
      <Loaded query={query} failedText={t('dashboard.loadFailed')}>
        {(data) => <IncomeExpenses data={data} />}
      </Loaded>
    </Part>
  );
}

function IncomeExpenses({ data }: { data: DashboardIncomeExpenses }) {
  const { t } = useTranslation();
  const { month, spent, waiting, byCategory, received, receivedMinusSpent } = data;
  return (
    <>
      <MonthHeading month={month} />
      <FigureList>
        {received && (
          <Figure testId="income-received" label={t('dashboard.collections.received')} value={formatInr(received)} />
        )}
        <Figure
          testId="spent"
          label={t('dashboard.income.spent')}
          value={formatInr(spent.amount)}
          link={leadsTo(LINKS.spent.to(month), 'spent', t)}
        />
        {receivedMinusSpent && (
          <Figure
            testId="difference"
            label={t('dashboard.income.difference')}
            {...signedAmount(receivedMinusSpent, t)}
          />
        )}
        <Figure
          testId="waiting"
          label={t('dashboard.income.waiting')}
          value={`${waiting.count}, ${formatInr(waiting.amount)}`}
          sub={t('dashboard.income.notInSpent')}
          link={leadsTo(LINKS.waiting.to(month), 'waiting', t)}
        />
      </FigureList>
      <h3 className="font-semibold">{t('dashboard.income.byCategory')}</h3>
      {byCategory.length === 0 ? (
        <p className="text-muted-foreground text-sm">{t('dashboard.income.noneSpent')}</p>
      ) : (
        <CategoryTable
          rows={byCategory}
          total={spent}
          hrefOf={(category) => LINKS.spentCategory.to(month, category)}
          testId="spent-by-category"
          totalTestId="spent-total"
        />
      )}
      {/* the line speaks of the income shown above it */}
      {received && <p className="text-muted-foreground text-sm">{t('dashboard.income.note')}</p>}
    </>
  );
}

function ComplaintsPart({ month }: { month: string }) {
  const { t } = useTranslation();
  const can = useCan('COMPLAINTS_MANAGE');
  const query = useDashboardComplaints(useHspClient(), month, can);
  if (!can) return null;
  return (
    <Part name="complaints" title={t('dashboard.complaints.title')}>
      <Loaded query={query} failedText={t('dashboard.loadFailed')}>
        {(data) => <Complaints data={data} />}
      </Loaded>
    </Part>
  );
}

function Complaints({ data: { month, now, raised, closed, asOf } }: { data: DashboardComplaints }) {
  const { t } = useTranslation();
  const figures = Object.keys(COMPLAINT_FIGURE_FILTERS) as (keyof typeof COMPLAINT_FIGURE_FILTERS)[];
  return (
    <>
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h3 className="font-semibold">{t('dashboard.today')}</h3>
        <p className="text-muted-foreground text-sm">{t('dashboard.asOf', { at: formatDateTime(asOf) })}</p>
      </div>
      <FigureList>
        {figures.map((name) => (
          <Figure
            key={name}
            testId={`complaints-${name}`}
            label={t(`complaints.figures.${name}`)}
            value={String(now[name])}
            link={leadsTo(LINKS.complaintsNow.to(name), 'complaintsNow', t)}
          />
        ))}
      </FigureList>
      <p className="text-sm" data-testid="complaints-rating">
        {ratingAverageText(now, t)}
      </p>
      <MonthHeading month={month} />
      <FigureList>
        <Figure testId="raised" label={t('dashboard.complaints.raised')} value={String(raised)} />
        <Figure
          testId="closed"
          label={t('dashboard.complaints.closed')}
          value={String(closed.total)}
          sub={closedHowText(closed, t)}
        />
      </FigureList>
    </>
  );
}
