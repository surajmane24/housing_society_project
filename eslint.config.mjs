// Root ESLint config (flat). BR-10 / AC-7.7: web and mobile code must call the API only through @hsp/shared/api.
import js from '@eslint/js';
import prettier from 'eslint-config-prettier';
import globals from 'globals';
import tseslint from 'typescript-eslint';

const useSharedApi = 'Use the API client from @hsp/shared (packages/shared/api). Do not call the network directly.';

const noDirectNetwork = {
  'no-restricted-globals': [
    'error',
    { name: 'fetch', message: useSharedApi },
    { name: 'XMLHttpRequest', message: useSharedApi },
  ],
  'no-restricted-properties': [
    'error',
    { object: 'window', property: 'fetch', message: useSharedApi },
    { object: 'globalThis', property: 'fetch', message: useSharedApi },
    { object: 'self', property: 'fetch', message: useSharedApi },
  ],
  'no-restricted-imports': [
    'error',
    {
      paths: ['axios', 'ky', 'openapi-fetch', 'node-fetch', 'cross-fetch'].map((name) => ({
        name,
        message: useSharedApi,
      })),
    },
  ],
};

export default tseslint.config(
  {
    ignores: [
      '.claude/**',
      '**/node_modules/**',
      '**/.next/**',
      '**/.expo/**',
      '**/dist/**',
      '**/coverage/**',
      'backend/**',
      'docs/**',
      'claude-setup/**',
      '_to_delete/**',
      'packages/shared/api/schema.d.ts',
      '**/next-env.d.ts',
    ],
  },
  js.configs.recommended,
  ...tseslint.configs.recommended,
  {
    languageOptions: { globals: { ...globals.node, ...globals.browser } },
    rules: { '@typescript-eslint/consistent-type-imports': 'error' },
  },
  // Apps: no direct network access anywhere, and zod only through @hsp/shared/validation (it switches off the JIT that a
  // content security policy forbids, AC-8.1; a plain 'zod' import could build a schema before that).
  {
    files: ['web/**/*.{ts,tsx,js,jsx,mjs}', 'mobile/**/*.{ts,tsx,js,jsx,mjs}'],
    rules: {
      ...noDirectNetwork,
      'no-restricted-imports': [
        'error',
        {
          paths: [
            ...noDirectNetwork['no-restricted-imports'][1].paths,
            { name: 'zod', message: 'Import z from @hsp/shared/validation (jitless, AC-8.1).' },
          ],
        },
      ],
    },
  },
  // Shared package: the same rule everywhere except the API folder (the one place that owns fetch).
  { files: ['packages/shared/**/*.{ts,tsx}'], ignores: ['packages/shared/api/**'], rules: noDirectNetwork },
  // Tests and tooling may use anything.
  { files: ['**/*.test.{ts,tsx}'], rules: { '@typescript-eslint/no-non-null-assertion': 'off' } },
  { files: ['scripts/**', '*.config.*'], languageOptions: { globals: globals.node } },
  // CommonJS tool configs (Metro, Babel, Jest) must use require().
  {
    files: ['**/*.config.js', 'mobile/*.js'],
    languageOptions: { globals: { ...globals.node, ...globals.jest } },
    rules: { '@typescript-eslint/no-require-imports': 'off' },
  },
  prettier,
);
