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
  closedHowText,
  flatsText,
  formatDateTime,
  formatInr,
  formatMonth,
  leadsTo,
  paymentsText,
  ratingAverageText,
  selectableMonths,
  signedAmount,
} from '@hsp/shared/format';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { ChoiceField } from '@/components/form/ChoiceField';
import { AppScreen } from '@/components/layout/AppScreen';
import { DetailsList } from '@/components/list/DetailsList';
import { Figure } from '@/components/list/Figure';
import { Loaded } from '@/components/list/Loaded';
import { useAskAgainOnReturn } from '@/lib/useAskAgainOnReturn';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

const LINKS = DASHBOARD_LINKS;

/**
 * S-59 on the phone: the same parts, requests and rules as the web (F-012 US-12). A part the person may not see is not there and is not asked
 * for; every number comes from the server. Only the figures marked `mobile` in `DASHBOARD_LINKS` are links (AC-12.2). No reports and no export.
 */
export function DashboardScreen() {
  const { t } = useTranslation();
  const [months] = useState(() => selectableMonths());
  const [month, setMonth] = useState(months[0]!);
  useAskAgainOnReturn(['dashboard']); // AC-3.10
  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header" testID="dashboard-title">
        {t('dashboard.title')}
      </Text>
      <ChoiceField
        testID="month"
        label={t('dashboard.month')}
        options={months.map((m) => ({ value: m, label: formatMonth(m) }))}
        value={month}
        onChange={setMonth}
        changeLabel={t('common.change')}
        chooseLabel={t('dashboard.month')}
      />
      <CollectionsPart month={month} />
      <IncomeExpensesPart month={month} />
      <ComplaintsPart month={month} />
    </AppScreen>
  );
}

/** Whether the person may see a part; false until his permissions are known. */
function useCan(permission: string): boolean {
  const me = useMe(useHspClient()).data;
  return me !== undefined && hasPermission(me.permissions, permission);
}

function Part({ name, title, children }: { name: string; title: string; children: ReactNode }) {
  return (
    <View style={styles.part} testID={`part-${name}`}>
      <Text style={styles.partTitle} accessibilityRole="header">
        {title}
      </Text>
      {children}
    </View>
  );
}

const Heading = ({ children }: { children: string }) => (
  <Text style={styles.heading} accessibilityRole="header">
    {children}
  </Text>
);

/** "Today" with the moment the figures are of: they do not follow the month (AC-3.7). */
function TodayHeading({ asOf }: { asOf: string }) {
  const { t } = useTranslation();
  return (
    <View>
      <Heading>{t('dashboard.today')}</Heading>
      <Text style={styles.muted}>{t('dashboard.asOf', { at: formatDateTime(asOf) })}</Text>
    </View>
  );
}

function CollectionsPart({ month }: { month: string }) {
  const { t } = useTranslation();
  const can = useCan('DUES_VIEW');
  const query = useDashboardCollections(useHspClient(), month, can);
  if (!can) return null;
  return (
    <Part name="collections" title={t('dashboard.collections.title')}>
      <Loaded query={query} failedText={t('dashboard.loadFailed')} retryTestID="retry-collections">
        {(data) => <Collections data={data} />}
      </Loaded>
    </Part>
  );
}

function Collections({ data: { month, billed, received, dues, asOf } }: { data: DashboardCollections }) {
  const { t } = useTranslation();
  return (
    <>
      <Heading>{formatMonth(month)}</Heading>
      {/* without BILLS_VIEW the server leaves it out: no line, never ₹0.00 */}
      {billed ? (
        <>
          <Figure testID="billed" label={t('dashboard.collections.billed')} value={formatInr(billed.total)} />
          <Figure
            testID="billed-monthly"
            label={t('dashboard.collections.monthly')}
            value={formatInr(billed.monthly)}
          />
          <Figure
            testID="billed-one-time"
            label={t('dashboard.collections.oneTime')}
            value={formatInr(billed.oneTime)}
          />
          <Figure
            testID="outstanding"
            label={t('dashboard.collections.outstanding')}
            value={formatInr(billed.outstanding)}
          />
        </>
      ) : null}
      <Figure
        testID="received"
        label={t('dashboard.collections.received')}
        value={formatInr(received.amount)}
        sub={paymentsText(received.count, t)}
      />
      <TodayHeading asOf={asOf} />
      <Figure
        testID="dues-total"
        label={t('dashboard.collections.totalDues')}
        value={formatInr(dues.total.amount)}
        sub={flatsText(dues.total.flats, t)}
        link={leadsTo(LINKS.totalDues.to(), 'totalDues', t)}
      />
      <Figure
        testID="dues-overdue"
        label={t('dues.overdueTitle')}
        value={formatInr(dues.overdue.amount)}
        sub={flatsText(dues.overdue.flats, t)}
        link={leadsTo(LINKS.overdue.to(), 'overdue', t)}
      />
      <Heading>{t('dashboard.collections.bands')}</Heading>
      {dues.bands.map((b) => (
        <Figure
          key={b.band}
          testID={`dues-${b.band}`}
          label={t(`dues.bands.${b.band}`)}
          value={formatInr(b.amount)}
          sub={flatsText(b.flats, t)}
          link={leadsTo(LINKS.overdueBand.to(b.band), 'overdueBand', t)}
        />
      ))}
      <Text style={styles.muted}>{t('dues.overdueNote')}</Text>
      <Figure
        testID="dues-advances"
        label={t('dashboard.collections.advances')}
        value={formatInr(dues.advance.amount)}
        sub={flatsText(dues.advance.flats, t)}
      />
      <Text style={styles.muted}>{t('dashboard.collections.note')}</Text>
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
      <Loaded query={query} failedText={t('dashboard.loadFailed')} retryTestID="retry-income">
        {(data) => <IncomeExpenses data={data} />}
      </Loaded>
    </Part>
  );
}

function IncomeExpenses({ data }: { data: DashboardIncomeExpenses }) {
  const { t } = useTranslation();
  const { month, spent, waiting, byCategory, received, receivedMinusSpent } = data;
  const counted = (s: { count: number; amount: string }) =>
    `${formatInr(s.amount)} (${t('expenses.summary.count')}: ${s.count})`;
  return (
    <>
      <Heading>{formatMonth(month)}</Heading>
      {received ? (
        <Figure testID="income-received" label={t('dashboard.collections.received')} value={formatInr(received)} />
      ) : null}
      <Figure testID="spent" label={t('dashboard.income.spent')} value={formatInr(spent.amount)} />
      {receivedMinusSpent ? (
        <Figure testID="difference" label={t('dashboard.income.difference')} {...signedAmount(receivedMinusSpent, t)} />
      ) : null}
      <Figure
        testID="waiting"
        label={t('dashboard.income.waiting')}
        value={`${waiting.count}, ${formatInr(waiting.amount)}`}
        sub={t('dashboard.income.notInSpent')}
      />
      <Heading>{t('dashboard.income.byCategory')}</Heading>
      {byCategory.length === 0 ? (
        <Text style={styles.muted}>{t('dashboard.income.noneSpent')}</Text>
      ) : (
        <DetailsList
          rows={[
            ...byCategory.map((c) => ({
              key: c.category,
              label: t(`expenses.category.${c.category}`),
              value: counted(c),
            })),
            { key: 'spent-total', label: t('expenses.summary.total'), value: counted(spent) },
          ]}
        />
      )}
      {/* the line speaks of the income shown above it */}
      {received ? <Text style={styles.muted}>{t('dashboard.income.note')}</Text> : null}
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
      <Loaded query={query} failedText={t('dashboard.loadFailed')} retryTestID="retry-complaints">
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
      <TodayHeading asOf={asOf} />
      {figures.map((name) => (
        <Figure
          key={name}
          testID={`complaints-${name}`}
          label={t(`complaints.figures.${name}`)}
          value={String(now[name])}
          link={leadsTo(LINKS.complaintsNow.to(name), 'complaintsNow', t)}
        />
      ))}
      <Text style={styles.text} testID="complaints-rating">
        {ratingAverageText(now, t)}
      </Text>
      <Heading>{formatMonth(month)}</Heading>
      <Figure testID="raised" label={t('dashboard.complaints.raised')} value={String(raised)} />
      <Figure
        testID="closed"
        label={t('dashboard.complaints.closed')}
        value={String(closed.total)}
        sub={closedHowText(closed, t)}
      />
    </>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  part: { gap: 12, marginTop: 8 },
  partTitle: { fontSize: 20, fontWeight: '600', color: colors.text },
  heading: { fontSize: 16, fontWeight: '600', color: colors.text },
  text: { fontSize: 14, color: colors.text },
  muted: { fontSize: 14, color: colors.muted },
});
