import type { NextConfig } from 'next';
import path from 'node:path';
import pkg from './package.json';

const nextConfig: NextConfig = {
  transpilePackages: ['@hsp/shared'],
  env: { NEXT_PUBLIC_APP_VERSION: pkg.version },
  // B-004 (ADR-019): only for the image of infra/server. `next start` and the browser tests stay without it.
  ...(process.env.HSP_WEB_STANDALONE === '1' && {
    output: 'standalone',
    outputFileTracingRoot: path.join(import.meta.dirname, '..'),
  }),
  // SEC-7: no "X-Powered-By: Next.js"
  poweredByHeader: false,
  async headers() {
    return [
      {
        source: '/(.*)',
        headers: [
          { key: 'X-Content-Type-Options', value: 'nosniff' },
          { key: 'Referrer-Policy', value: 'strict-origin-when-cross-origin' },
          { key: 'X-Frame-Options', value: 'DENY' },
        ],
      },
    ];
  },
  // `next dev` would otherwise write/refresh web/AGENTS.md (generated agent text).
  agentRules: false,
  experimental: { agentUpgrade: false },
};

export default nextConfig;
