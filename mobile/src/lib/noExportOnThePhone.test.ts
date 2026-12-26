import { existsSync, readFileSync } from 'node:fs';
import path from 'node:path';
import * as api from '@hsp/shared/api';
import { APP_ROOT, appSources } from '@/test/appSources';

describe('no report and no export in the phone app (F-012 AC-12.3)', () => {
  // every function of the shared API that makes a file of a list or a report; a new one is found by its name
  const exports = Object.keys(api).filter((name) => /export|ReportFile/i.test(name));
  const offenders = (pattern: RegExp) => appSources().filter((f) => pattern.test(readFileSync(f, 'utf8')));

  it('knows the export functions of today', () =>
    expect(exports).toEqual(
      expect.arrayContaining([
        'downloadReportFile',
        'downloadDuesExport',
        'downloadPaymentsExport',
        'downloadExpensesExport',
        'exportFlats',
        'useExport',
        'useExportFlats',
      ]),
    ));

  it('no file of the app names one of them, nor the address of an export or a report', () => {
    expect(appSources().length).toBeGreaterThan(100);
    expect(offenders(new RegExp(`\\b(${exports.join('|')})\\b`))).toEqual([]);
    expect(offenders(/\/export\b|\/v1\/reports|['"`]\/reports|ExportFileFormat/)).toEqual([]);
  });

  it('there is no page "Reports"', () => {
    for (const page of ['reports', 'reports.tsx'])
      expect(existsSync(path.join(APP_ROOT, 'app/(app)', page))).toBe(false);
  });
});
