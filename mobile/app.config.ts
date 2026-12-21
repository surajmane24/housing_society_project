import type { ExpoConfig } from 'expo/config';

// F-010 (design 6.3, DC-10): the Firebase file of an EAS build comes from the build's secret file; it is never in git, and nothing
// else (export, tests, Expo Go) needs it.
const googleServicesFile = process.env.GOOGLE_SERVICES_JSON;

const config: ExpoConfig = {
  name: process.env.EXPO_PUBLIC_APP_NAME ?? 'HSP',
  slug: 'hsp',
  version: '0.1.0',
  orientation: 'portrait',
  scheme: 'hsp',
  userInterfaceStyle: 'automatic',
  ios: { supportsTablet: true, bundleIdentifier: 'com.hsp.app' },
  android: { package: 'com.hsp.app', ...(googleServicesFile ? { googleServicesFile } : {}) },
  plugins: ['expo-router', 'expo-localization', 'expo-secure-store', 'expo-sharing', 'expo-notifications'],
  experiments: { typedRoutes: true },
};

export default config;
