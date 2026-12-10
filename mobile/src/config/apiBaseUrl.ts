import { Platform } from 'react-native';

/**
 * Where the API is, from the phone's point of view:
 * 1. EXPO_PUBLIC_API_BASE_URL when set (staging, tunnels);
 * 2. the dev machine that serves the Expo bundle (the host in hostUri), port 8080: works from a real phone on the same Wi-Fi;
 * 3. the Android emulator's alias for the host machine, 10.0.2.2.
 */
export function resolveApiBaseUrl(
  opts: { env?: string | undefined; hostUri?: string | null | undefined; os?: string } = {},
): string {
  const env = 'env' in opts ? opts.env : process.env.EXPO_PUBLIC_API_BASE_URL;
  if (env) return env;
  const host = opts.hostUri?.split(':')[0];
  if (host) return `http://${host}:8080`;
  return (opts.os ?? Platform.OS) === 'android' ? 'http://10.0.2.2:8080' : 'http://localhost:8080';
}
