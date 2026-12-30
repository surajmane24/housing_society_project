import { defineConfig } from '@playwright/test';
import tests from './playwright.config';

/** The pictures of the main screens in Hindi and Marathi (B-024): a tool to look at the texts, no test, so it is not a part of `e2e`. See web/README.md. */
export default defineConfig({ ...tests, testMatch: '*.pictures.ts', timeout: 1_500_000 });
