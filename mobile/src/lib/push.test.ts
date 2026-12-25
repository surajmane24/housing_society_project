import type { HspClient } from '@hsp/shared/api';
import * as Notifications from 'expo-notifications';
import { Platform } from 'react-native';
import { installationId, pushTarget, registerForPush, unregisterPush, watchPushTaps, watchPushToken } from '@/lib/push';

jest.mock('expo-secure-store', () => {
  const values = new Map<string, string>();
  return {
    WHEN_UNLOCKED_THIS_DEVICE_ONLY: 'WHEN_UNLOCKED_THIS_DEVICE_ONLY',
    getItemAsync: jest.fn((key: string) => Promise.resolve(values.get(key) ?? null)),
    setItemAsync: jest.fn((key: string, value: string) => {
      values.set(key, value);
      return Promise.resolve();
    }),
    deleteItemAsync: jest.fn((key: string) => {
      values.delete(key);
      return Promise.resolve();
    }),
    __values: values,
  };
});

const store = (jest.requireMock('expo-secure-store') as { __values: Map<string, string> }).__values;
const N = Notifications as jest.Mocked<typeof Notifications>;
const ITEM = '0f8fad5b-d9cb-469f-a165-70867728950e';

function fakeClient() {
  type Call = (path: string, init: unknown) => Promise<unknown>;
  const answer = () => Promise.resolve({ data: undefined, response: { ok: true, status: 204 } });
  const PUT = jest.fn<ReturnType<Call>, Parameters<Call>>(answer);
  const DELETE = jest.fn<ReturnType<Call>, Parameters<Call>>(answer);
  return { client: { PUT, DELETE } as unknown as HspClient, PUT, DELETE };
}

function setOs(os: 'ios' | 'android') {
  Object.defineProperty(Platform, 'OS', { value: os, configurable: true });
}

function granted() {
  N.getPermissionsAsync.mockResolvedValue({ granted: true, canAskAgain: true, status: 'granted' } as never);
}

function response(data: Record<string, unknown>) {
  return { notification: { request: { content: { data } } }, actionIdentifier: 'default' } as never;
}

beforeEach(() => {
  jest.clearAllMocks();
  store.clear();
  setOs('android');
  N.getPermissionsAsync.mockResolvedValue({ granted: false, canAskAgain: true, status: 'undetermined' } as never);
  N.requestPermissionsAsync.mockResolvedValue({ granted: false, canAskAgain: false, status: 'denied' } as never);
  N.getDevicePushTokenAsync.mockRejectedValue(new Error('no push'));
  N.getLastNotificationResponseAsync.mockResolvedValue(null);
});

describe('registerForPush (AC-7.1)', () => {
  it('asks for the permission; refused registers nothing and the app goes on', async () => {
    const { client, PUT } = fakeClient();
    await expect(registerForPush(client, 'en')).resolves.toBe('refused');
    expect(N.requestPermissionsAsync).toHaveBeenCalledTimes(1);
    expect(N.getDevicePushTokenAsync).not.toHaveBeenCalled();
    expect(PUT).not.toHaveBeenCalled();
  });

  it('does not ask again when the phone says it may not', async () => {
    N.getPermissionsAsync.mockResolvedValue({ granted: false, canAskAgain: false, status: 'denied' } as never);
    const { client, PUT } = fakeClient();
    await expect(registerForPush(client, 'en')).resolves.toBe('refused');
    expect(N.requestPermissionsAsync).not.toHaveBeenCalled();
    expect(PUT).not.toHaveBeenCalled();
  });

  it('allowed: sends the native Android token with this installation id and the app language', async () => {
    N.requestPermissionsAsync.mockResolvedValue({ granted: true, canAskAgain: true, status: 'granted' } as never);
    N.getDevicePushTokenAsync.mockResolvedValue({ type: 'android', data: 'fcm-token:APA91b_0123456789' } as never);
    const { client, PUT } = fakeClient();
    await expect(registerForPush(client, 'mr')).resolves.toBe('registered');
    expect(N.setNotificationChannelAsync).toHaveBeenCalledWith('default', expect.anything());
    const id = await installationId();
    expect(id).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
    expect(PUT).toHaveBeenCalledWith('/api/v1/me/devices/{installationId}', {
      params: { path: { installationId: id } },
      body: { platform: 'ANDROID', pushToken: 'fcm-token:APA91b_0123456789', appLanguage: 'mr' },
    });
    // the same installation id the next time
    await registerForPush(client, 'mr');
    expect((PUT.mock.calls[1]![1] as { params: { path: { installationId: string } } }).params.path.installationId).toBe(
      id,
    );
  });

  it('iOS sends the APNs token as IOS', async () => {
    setOs('ios');
    granted();
    N.getDevicePushTokenAsync.mockResolvedValue({ type: 'ios', data: 'a1b2c3d4e5f60718293a4b5c6d7e8f90' } as never);
    const { client, PUT } = fakeClient();
    await expect(registerForPush(client, 'en')).resolves.toBe('registered');
    expect(N.setNotificationChannelAsync).not.toHaveBeenCalled();
    expect((PUT.mock.calls[0]![1] as { body: { platform: string } }).body.platform).toBe('IOS');
  });

  it('Expo Go has no native token: caught, said once, nothing registered (trap 14)', async () => {
    granted();
    const warn = jest.spyOn(console, 'warn').mockImplementation(() => undefined);
    const { client, PUT } = fakeClient();
    await expect(registerForPush(client, 'en')).resolves.toBe('unavailable');
    await expect(registerForPush(client, 'en')).resolves.toBe('unavailable');
    expect(PUT).not.toHaveBeenCalled();
    expect(warn.mock.calls.length).toBeLessThanOrEqual(1);
    warn.mockRestore();
  });

  it('a server error is not thrown into the app', async () => {
    granted();
    N.getDevicePushTokenAsync.mockResolvedValue({ type: 'android', data: 'fcm-token-0123456789' } as never);
    const { client, PUT } = fakeClient();
    PUT.mockRejectedValueOnce(new Error('403'));
    await expect(registerForPush(client, 'en')).resolves.toBe('failed');
  });
});

describe('token refresh', () => {
  it('a new token is registered again', async () => {
    let listener: ((t: Notifications.DevicePushToken) => void) | undefined;
    const remove = jest.fn();
    N.addPushTokenListener.mockImplementation((l) => {
      listener = l as never;
      return { remove } as never;
    });
    const { client, PUT } = fakeClient();
    const stop = watchPushToken(client, () => 'hi');
    listener!({ type: 'android', data: 'rotated-token-0123456789' } as never);
    await new Promise((r) => setTimeout(r, 0));
    await new Promise((r) => setTimeout(r, 0));
    expect((PUT.mock.calls[0]![1] as { body: unknown }).body).toEqual({
      platform: 'ANDROID',
      pushToken: 'rotated-token-0123456789',
      appLanguage: 'hi',
    });
    stop();
    expect(remove).toHaveBeenCalled();
  });
});

describe('unregisterPush (AC-7.4)', () => {
  it('removes this installation before the logout; nothing when it never registered', async () => {
    const { client, DELETE } = fakeClient();
    await unregisterPush(client);
    expect(DELETE).not.toHaveBeenCalled();
    const id = await installationId();
    await unregisterPush(client);
    expect(DELETE).toHaveBeenCalledWith('/api/v1/me/devices/{installationId}', {
      params: { path: { installationId: id } },
    });
  });

  it('never blocks or breaks the logout', async () => {
    const { client, DELETE } = fakeClient();
    await installationId();
    DELETE.mockRejectedValueOnce(new Error('offline'));
    await expect(unregisterPush(client)).resolves.toBeUndefined();
    DELETE.mockImplementationOnce(() => new Promise(() => undefined));
    await expect(unregisterPush(client, 20)).resolves.toBeUndefined();
  });
});

describe('taps (AC-7.3, AC-7.8)', () => {
  it('only a valid Inbox item id opens something', () => {
    expect(pushTarget(response({ inboxItemId: ITEM }))).toBe(`/notifications/${ITEM}?open=1`);
    expect(pushTarget(response({ inboxItemId: ITEM.toUpperCase() }))).toBe(`/notifications/${ITEM}?open=1`);
    expect(pushTarget(response({ inboxItemId: '../../profile' }))).toBeNull();
    expect(pushTarget(response({ inboxItemId: `${ITEM}/../x` }))).toBeNull();
    expect(pushTarget(response({ url: 'https://evil.example' }))).toBeNull();
    expect(pushTarget(response({}))).toBeNull();
    expect(pushTarget(null)).toBeNull();
  });

  it('tapOpensItemAfterLogin: logged in it opens the item; logged out it is kept for after the login', async () => {
    let tap: ((r: Notifications.NotificationResponse) => void) | undefined;
    N.addNotificationResponseReceivedListener.mockImplementation((l) => {
      tap = l as never;
      return { remove: jest.fn() } as never;
    });
    const open = jest.fn();
    const remember = jest.fn();
    let signedIn = false;
    const stop = watchPushTaps({ signedIn: () => signedIn, open, remember });
    tap!(response({ inboxItemId: ITEM }));
    expect(remember).toHaveBeenCalledWith(`/notifications/${ITEM}?open=1`);
    expect(open).not.toHaveBeenCalled();
    signedIn = true;
    tap!(response({ inboxItemId: ITEM }));
    expect(open).toHaveBeenCalledWith(`/notifications/${ITEM}?open=1`);
    stop();
  });

  it('the push that started the app is opened too', async () => {
    N.getLastNotificationResponseAsync.mockResolvedValue(response({ inboxItemId: ITEM }));
    const remember = jest.fn();
    watchPushTaps({ signedIn: () => false, open: jest.fn(), remember });
    await new Promise((r) => setTimeout(r, 0));
    expect(remember).toHaveBeenCalledWith(`/notifications/${ITEM}?open=1`);
  });
});
