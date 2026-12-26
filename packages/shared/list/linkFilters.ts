import { COMPLAINT_CATEGORIES, COMPLAINT_FIGURE_FILTERS, DUES_BANDS } from '../constants';
import { EXPENSE_CATEGORIES, EXPENSE_STATUSES } from '../validation/expenses';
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
