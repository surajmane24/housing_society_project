import * as SecureStore from 'expo-secure-store';
import { createSecureTokenStore, REFRESH_TOKEN_KEY } from './secureTokenStore';

jest.mock('expo-secure-store', () => {
  const data = new Map<string, string>();
  return {
    WHEN_UNLOCKED_THIS_DEVICE_ONLY: 'WHEN_UNLOCKED_THIS_DEVICE_ONLY',
    getItemAsync: jest.fn(async (k: string) => data.get(k) ?? null),
    setItemAsync: jest.fn(async (k: string, v: string) => void data.set(k, v)),
    deleteItemAsync: jest.fn(async (k: string) => void data.delete(k)),
  };
});

describe('renewal token in the protected storage (AC-2.8, design 6.3)', () => {
  it('writes only to the secure store, readable while unlocked and only on this device, and removes it on clear', async () => {
    const store = createSecureTokenStore();
    expect(await store.get()).toBeNull();
    await store.set('token-1');
    expect(SecureStore.setItemAsync).toHaveBeenCalledWith(REFRESH_TOKEN_KEY, 'token-1', {
      keychainAccessible: 'WHEN_UNLOCKED_THIS_DEVICE_ONLY',
    });
    expect(await store.get()).toBe('token-1');
    await store.clear();
    expect(SecureStore.deleteItemAsync).toHaveBeenCalledWith(REFRESH_TOKEN_KEY);
    expect(await store.get()).toBeNull();
  });
});
