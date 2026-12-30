import type { DeviceMarkStore, RefreshTokenStore } from '@hsp/shared/auth';
import * as SecureStore from 'expo-secure-store';

export const REFRESH_TOKEN_KEY = 'hsp.refreshToken';

/**
 * The renewal token goes ONLY to the phone's protected storage (Keychain on iOS, Keystore on Android), never to ordinary
 * app storage (AC-2.8). `WHEN_UNLOCKED_THIS_DEVICE_ONLY`: readable only while the phone is unlocked, and not copied to
 * another device by a backup (design 6.3).
 */
export function createSecureTokenStore(): RefreshTokenStore {
  return {
    get: () => SecureStore.getItemAsync(REFRESH_TOKEN_KEY),
    set: (token) =>
      SecureStore.setItemAsync(REFRESH_TOKEN_KEY, token, {
        keychainAccessible: SecureStore.WHEN_UNLOCKED_THIS_DEVICE_ONLY,
      }),
    clear: () => SecureStore.deleteItemAsync(REFRESH_TOKEN_KEY),
  };
}

export const DEVICE_MARK_KEY = 'hsp.deviceMark';

/** F-025 (AC-12.3), B-090: the marks of a known device, one text of the server that is never looked into. It stays after a log-out; a new install or cleared app data has none. */
export const deviceMarkStore: DeviceMarkStore = {
  get: () => SecureStore.getItemAsync(DEVICE_MARK_KEY),
  set: (mark) =>
    SecureStore.setItemAsync(DEVICE_MARK_KEY, mark, { keychainAccessible: SecureStore.WHEN_UNLOCKED_THIS_DEVICE_ONLY }),
};

export const INSTALLATION_KEY = 'hsp.installationId';

/**
 * F-010 (design 6.3): the id of this app installation for the push registration, a UUID made once. Not a secret, but kept in the same
 * protected storage (the only storage the app uses, AC-2.8); a new install or cleared app data gets a new one.
 */
export const installationIdStore = {
  get: () => SecureStore.getItemAsync(INSTALLATION_KEY),
  set: (id: string) =>
    SecureStore.setItemAsync(INSTALLATION_KEY, id, { keychainAccessible: SecureStore.WHEN_UNLOCKED_THIS_DEVICE_ONLY }),
};
