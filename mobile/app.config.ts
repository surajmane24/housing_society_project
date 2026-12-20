import type { ExpoConfig } from 'expo/config';

const config: ExpoConfig = {
  name: process.env.EXPO_PUBLIC_APP_NAME ?? 'HSP',
  slug: 'hsp',
  version: '0.1.0',
  orientation: 'portrait',
  scheme: 'hsp',
  userInterfaceStyle: 'automatic',
  ios: { supportsTablet: true, bundleIdentifier: 'com.hsp.app' },
  android: { package: 'com.hsp.app' },
  plugins: ['expo-router', 'expo-localization', 'expo-secure-store', 'expo-sharing'],
  experiments: { typedRoutes: true },
};

export default config;
