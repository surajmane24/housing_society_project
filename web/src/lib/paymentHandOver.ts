import { isDay, pickFilters, type LinkParams } from '@hsp/shared/links';
import { PAYMENT_MODES, type PaymentFormValues } from '@hsp/shared/validation';

const KEY = 'hsp.paymentForm';

/** What a line of a bank statement says of a payment: no name, no bank text. */
export type HandedOver = Partial<Pick<PaymentFormValues, 'amount' | 'receivedOn' | 'mode' | 'chequeNumber'>>;

/**
 * Fills the form "Record payment" of a flat (S-29) from another page of the same tab. Never through the address: that stays in the history of the
 * browser, and whoever writes a link could fill the form (F-012.1 A-12).
 */
export function handOverPayment(flatId: string, values: HandedOver): void {
  try {
    window.sessionStorage.setItem(KEY, JSON.stringify({ flatId, ...values }));
  } catch {
    /* no store in this browser: the form opens empty */
  }
}

/** Takes what was handed over, once. For another flat it is thrown away; a value that is not allowed is left out. */
export function takeHandedOverPayment(flatId: string): HandedOver {
  try {
    const stored = window.sessionStorage.getItem(KEY);
    window.sessionStorage.removeItem(KEY);
    const entry = JSON.parse(stored ?? 'null') as LinkParams | null;
    if (entry?.flatId !== flatId) return {};
    const picked = pickFilters(entry, {
      amount: (v) => /^[1-9]\d{0,7}\.\d{2}$|^0\.\d{2}$/.test(v),
      receivedOn: isDay,
      mode: PAYMENT_MODES,
      chequeNumber: (v) => /^\d{6}$/.test(v),
    });
    // "all" is an empty filter of a list; here it is no value
    return Object.fromEntries(Object.entries(picked).filter(([, v]) => v !== '')) as HandedOver;
  } catch {
    return {};
  }
}
