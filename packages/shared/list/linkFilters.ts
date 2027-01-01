import { COMPLAINT_CATEGORIES, COMPLAINT_FIGURE_FILTERS, DUES_BANDS } from '../constants';
import { EXPENSE_CATEGORIES, EXPENSE_STATUSES } from '../validation/expenses';
import { PAYMENT_MODES } from '../validation/payments';
import { isDay, isId, isMonth, pickFilters, type LinkParams } from './pickFilters';

const FIGURES = Object.keys(COMPLAINT_FIGURE_FILTERS) as (keyof typeof COMPLAINT_FIGURE_FILTERS)[];

/** The first filters of each list that can be opened from a link, for web and phone. The other end of `DASHBOARD_LINKS`. */
export const linkFilters = {
  bills: (params: LinkParams) =>
    pickFilters(params, {
      month: isMonth,
      flatId: isId,
      chargeId: isId,
      status: ['ISSUED', 'CANCELLED'],
      kind: ['MONTHLY', 'ONE_TIME'],
      billDateFrom: isDay,
      billDateTo: isDay,
    }),
  dues: (params: LinkParams) =>
    pickFilters(params, { view: ['DUES', 'ADVANCE'], overdueOnly: ['true'], band: DUES_BANDS }),
  payments: (params: LinkParams) =>
    pickFilters(params, { status: ['RECORDED', 'REVERSED'], receivedFrom: isDay, receivedTo: isDay }),
  /** The form "Record payment" for a line of a bank statement (F-012.1 AC-6.5). It only fills the form; a person checks it and saves. */
  recordPayment: (params: LinkParams) =>
    pickFilters(params, {
      amount: (v) => /^[1-9]\d{0,7}\.\d{2}$|^0\.\d{2}$/.test(v),
      receivedOn: isDay,
      mode: PAYMENT_MODES,
      chequeNumber: (v) => /^\d{6}$/.test(v),
    }),
  /** `COUNTED`: Recorded or Approved, what a sum of expenses counts. */
  expenses: (params: LinkParams) =>
    pickFilters(params, { month: isMonth, category: EXPENSE_CATEGORIES, status: ['COUNTED', ...EXPENSE_STATUSES] }),
  /** `figure` stands for the filter behind a number above the list; `pastTarget=true` comes from the weekly summary (F-009 AC-13.11). */
  complaints: (params: LinkParams) => {
    const { figure, ...filters } = pickFilters(params, {
      figure: FIGURES,
      pastTarget: ['true'],
      category: COMPLAINT_CATEGORIES,
      from: isDay,
      to: isDay,
    });
    const chosen = FIGURES.find((name) => name === figure);
    return { ...filters, ...(chosen ? COMPLAINT_FIGURE_FILTERS[chosen] : {}) };
  },
};
