import type { NextConfig } from 'next';
import pkg from './package.json';

const nextConfig: NextConfig = {
  transpilePackages: ['@hsp/shared'],
  env: { NEXT_PUBLIC_APP_VERSION: pkg.version },
  // `next dev` would otherwise write/refresh web/AGENTS.md (generated agent text).
  agentRules: false,
  experimental: { agentUpgrade: false },
};

export default nextConfig;
