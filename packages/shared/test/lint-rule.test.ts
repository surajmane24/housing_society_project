import { ESLint } from 'eslint';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';

const root = resolve(__dirname, '..', '..', '..');

describe('lint rule: no direct network access outside @hsp/shared/api (AC-7.7, BR-10)', () => {
  it('flags fetch, window.fetch, globalThis.fetch, XMLHttpRequest and axios', async () => {
    const eslint = new ESLint({ cwd: root });
    const [result] = await eslint.lintFiles(['packages/shared/test-fixtures/uses-fetch.ts']);
    const rules = result!.messages.map((m) => m.ruleId);
    expect(rules.filter((r) => r === 'no-restricted-globals')).toHaveLength(2); // fetch + XMLHttpRequest
    expect(rules.filter((r) => r === 'no-restricted-properties')).toHaveLength(2);
    expect(rules).toContain('no-restricted-imports');
  }, 30_000);

  it('does not flag the API client folder itself', async () => {
    const eslint = new ESLint({ cwd: root });
    const [result] = await eslint.lintFiles(['packages/shared/api/client.ts']);
    expect(result!.messages.filter((m) => m.ruleId?.startsWith('no-restricted'))).toEqual([]);
  }, 30_000);
});
