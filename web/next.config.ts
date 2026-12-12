import type { NextConfig } from 'next';
import pkg from './package.json';

const nextConfig: NextConfig = {
  transpilePackages: ['@hsp/shared'],
  env: { NEXT_PUBLIC_APP_VERSION: pkg.version },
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
