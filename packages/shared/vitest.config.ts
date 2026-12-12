import { defineConfig } from 'vitest/config';

export default defineConfig({
  test: {
    environment: 'node',
    include: ['**/*.test.{ts,tsx}'],
    exclude: ['node_modules', 'coverage', 'test-fixtures'],
    coverage: {
      provider: 'v8',
      include: ['api/**', 'auth/**', 'validation/**', 'i18n/**', 'format/**'],
      exclude: ['api/schema.d.ts', '**/*.test.*'],
      reporter: ['text', 'lcov'],
    },
  },
});
