import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../api/errors';
import { exportPeriodError } from '../api/files';
import { createI18n } from '../i18n';
import { blobToBase64, blobToDataUrl, exportProblemText, fileProblemText } from './files';

const i18n = createI18n('en');
const limits = { maxFiles: 5, maxMegabytes: 5 };
const text = (problem: unknown, lang = 'en') => fileProblemText(problem, i18n.getFixedT(lang), limits);
const error = (code: string, details: Record<string, unknown> = {}) =>
  new ApiError({ code, status: 400, detail: 'server words', details } as never);

describe('fileProblemText (AC-2.2)', () => {
  it('has its own words for every reason', () => {
    expect(text('EMPTY')).toBe('This file is empty.');
    expect(text('TOO_LARGE')).toBe('This file is larger than 5 MB.');
    expect(text('TOO_MANY')).toBe('At most 5 files can be attached.');
    expect(text(error('FILE_REFUSED', { reason: 'TYPE' }))).toBe('Only JPEG, PNG or PDF files are accepted.');
    expect(text(error('FILE_REFUSED', { reason: 'UNREADABLE' }))).toContain('cannot be read');
    expect(text(error('FILE_REFUSED', { reason: 'TOO_MANY_PIXELS' }))).toContain('50 million');
  });
  it('an upload that is too large or too frequent does not speak of imports or codes', () => {
    expect(text(error('FILE_TOO_LARGE'))).toBe('This file is larger than 5 MB.');
    expect(text(error('RATE_LIMITED', { retryAfterSeconds: 600 }))).toMatch(
      /^You uploaded too many files in one hour\. Please try again in .*10/,
    );
  });
  it('an unknown reason, the storage and the limit have the text of their code', () => {
    expect(text(error('FILE_REFUSED', { reason: 'NEW' }))).toContain('cannot be used');
    expect(text(error('FILE_STORAGE_UNAVAILABLE'))).toBe('Files cannot be saved right now. Please try again.');
    expect(text(error('FILE_LIMIT_REACHED', { max: 20 }))).toContain('not saved yet');
  });
  it('the virus check: refused, and not available (AC-B065.2, .3)', () => {
    const texts = {
      en: [
        'This PDF was refused by the virus check. It was not saved.',
        'PDF files cannot be checked at the moment. Please try again later, or attach a photo (JPEG or PNG).',
      ],
      hi: [
        'वायरस जाँच ने यह PDF अस्वीकार कर दी। इसे सहेजा नहीं गया।',
        'अभी PDF फ़ाइलों की जाँच नहीं हो पा रही है। कृपया बाद में फिर कोशिश करें, या फ़ोटो (JPEG या PNG) जोड़ें।',
      ],
      mr: [
        'व्हायरस तपासणीने ही PDF नाकारली. ती जतन केली नाही.',
        'सध्या PDF फाइल तपासता येत नाहीत. कृपया नंतर पुन्हा प्रयत्न करा, किंवा फोटो (JPEG किंवा PNG) जोडा.',
      ],
    };
    for (const [lang, [refused, away]] of Object.entries(texts)) {
      expect(text(error('FILE_REFUSED', { reason: 'VIRUS' }), lang)).toBe(refused);
      expect(text(error('FILE_SCAN_UNAVAILABLE'), lang)).toBe(away);
    }
  });
  it('reading a good picture took too long (AC-B084.1, .2); a broken one keeps its text (.3)', () => {
    const texts = {
      en: 'Reading this picture took too long. Please try again.',
      hi: 'इस तस्वीर को पढ़ने में बहुत समय लगा। कृपया फिर कोशिश करें।',
      mr: 'हे चित्र वाचायला खूप वेळ लागला. कृपया पुन्हा प्रयत्न करा.',
    };
    for (const [lang, tookTooLong] of Object.entries(texts))
      expect(text(error('FILE_REFUSED', { reason: 'TOOK_TOO_LONG' }), lang)).toBe(tookTooLong);
    expect(text(error('FILE_REFUSED', { reason: 'UNREADABLE' }))).toBe(
      'This picture cannot be read. Take the photo again or choose another file.',
    );
  });
  it('a busy proxy is not the virus check: told apart by the code, not by the status', () => {
    expect(text(error('SERVICE_UNAVAILABLE'))).toBe('The server is busy. Please try again in a minute.');
  });
  it('too many at the same moment does not speak of an hour', () => {
    expect(text(error('RATE_LIMITED', { limit: 'file-transfers', retryAfterSeconds: 5 }))).toBe(
      'Too many files at the same time. Please wait until one is finished and try again.',
    );
    expect(text(error('RATE_LIMITED', { limit: 'requests-at-a-time', retryAfterSeconds: 5 }))).toBe(
      'Too many requests at the same time. Please wait a moment and try again.',
    );
    expect(text(error('RATE_LIMITED', { limit: 'heavy-picture', retryAfterSeconds: 600 }))).toMatch(/in one hour.*10/);
  });
  it('speaks Hindi and Marathi', () => {
    for (const lang of ['hi', 'mr'])
      expect(text('TOO_LARGE', lang)).toMatch(/[\u0900-\u097f].*5 MB|5 MB.*[\u0900-\u097f]/);
  });
});

describe('blobToDataUrl', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('takes the type from the kind, never from the blob', async () => {
    const blob = new Blob(['hi'], { type: 'text/html' });
    expect(await blobToDataUrl(blob, 'JPEG')).toBe('data:image/jpeg;base64,aGk=');
    expect(await blobToDataUrl(blob, 'PNG')).toBe('data:image/png;base64,aGk=');
  });
  it('reads a large file in pieces', async () => {
    const bytes = new Uint8Array(200_000).fill(7);
    expect(atob(await blobToBase64(new Blob([bytes])))).toHaveLength(200_000);
  });
  it('uses the FileReader where a blob has no arrayBuffer (React Native)', async () => {
    class Reader {
      result = '';
      onload = () => {};
      readAsDataURL() {
        this.result = 'data:application/octet-stream;base64,aGk=';
        this.onload();
      }
    }
    vi.stubGlobal('FileReader', Reader);
    expect(await blobToDataUrl({} as Blob, 'PNG')).toBe('data:image/png;base64,aGk=');
  });
});

describe('exportProblemText (F-012 3.3)', () => {
  const words = (problem: unknown, lang = 'en') => exportProblemText(problem, i18n.getFixedT(lang));
  it('too many files does not speak of login codes, and a long list says what to use', () => {
    expect(words(error('RATE_LIMITED', { retryAfterSeconds: 600 }))).toMatch(
      /^You made too many files in one hour\. Please try again in .*10/,
    );
    expect(words(error('RATE_LIMITED', { retryAfterSeconds: 30, limit: 'reads' }))).toBe(
      'Too many requests. Please wait a minute and try again.',
    );
    expect(words(error('EXPORT_TOO_LARGE', { reason: 'PDF_ROWS' }))).toBe(
      'This list is too long for a PDF. Use Excel.',
    );
    expect(words(error('EXPORT_TOO_LARGE', { reason: 'ROWS' }))).toContain('Too many rows');
    expect(words(exportPeriodError('MISSING'))).toBe('Please set the period first.');
    expect(words(exportPeriodError('TOO_LONG', 366))).toBe('Please choose a shorter period. At most 366 days.');
    expect(words(error('EXPORT_TOOK_TOO_LONG'))).toBe(
      'Making this file took too long. Please choose a shorter period.',
    );
    expect(words(error('EXPORT_TOOK_TOO_LONG', { reason: 'NO_PERIOD' }))).toBe(
      'Making this file took too long. Please try again in a few minutes.',
    );
    expect(words(error('EXPORT_IN_PROGRESS'))).toBe('Your last export is still being made. Please wait.');
  });
  it.each(['hi', 'mr'])('%s has its own words', (lang) => {
    for (const e of [
      error('RATE_LIMITED', { retryAfterSeconds: 600 }),
      error('EXPORT_TOO_LARGE', { reason: 'PDF_ROWS' }),
      error('EXPORT_SERVER_BUSY'),
      error('EXPORT_TOOK_TOO_LONG'),
      error('EXPORT_TOOK_TOO_LONG', { reason: 'NO_PERIOD' }),
      error('EXPORT_IN_PROGRESS'),
      exportPeriodError('MISSING'),
      exportPeriodError('TOO_LONG', 366),
    ])
      expect(words(e, lang)).toMatch(/[\u0900-\u097f]/);
  });
});
