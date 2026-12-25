import { newRequestKey, registerDevice, unregisterDevice, type HspClient } from '@hsp/shared/api';
import * as Notifications from 'expo-notifications';
import { Platform } from 'react-native';
import { installationIdStore } from '@/lib/secureTokenStore';

/**
 * F-010 push on the phone (US-7, design 6.3, D-6, D-18). Native push tokens (FCM on Android, APNs on iOS), never the Expo push service.
 * The token goes only to the server (N11); it is not kept on the phone, not logged and not shown.
 */

export type PushLanguage = 'en' | 'hi' | 'mr';
export type RegisterResult = 'registered' | 'refused' | 'unavailable' | 'failed';

/** This installation's id: a UUID made once and kept in the phone's protected storage (a new install gets a new one). */
export async function installationId(): Promise<string> {
  const known = await installationIdStore.get();
  if (known) return known;
  const made = newRequestKey();
  await installationIdStore.set(made);
  return made;
}

let unavailableLogged = false;

/**
 * AC-7.1: after login (and at every start with a session) asks for the permission; refused → nothing is registered and the app works
 * as before (inbox). Then sends the phone's native push token to the server. In Expo Go on Android there is no native token: the
 * error is caught and logged once, the inbox keeps working (trap 14).
 */
export async function registerForPush(client: HspClient, language: PushLanguage): Promise<RegisterResult> {
  try {
    if (Platform.OS === 'android') {
      // Android 13+ shows the permission prompt only when a channel exists
      await Notifications.setNotificationChannelAsync('default', {
        name: 'HSP',
        importance: Notifications.AndroidImportance.DEFAULT,
      });
    }
    let permission = await Notifications.getPermissionsAsync();
    if (!permission.granted && permission.canAskAgain) {
      permission = await Notifications.requestPermissionsAsync();
    }
    if (!permission.granted) return 'refused';
  } catch {
    return 'unavailable';
  }
  let token: Notifications.DevicePushToken;
  try {
    token = await Notifications.getDevicePushTokenAsync();
  } catch {
    if (!unavailableLogged) {
      unavailableLogged = true;
      console.warn('Push is not available in this app build (Expo Go); the inbox still works.');
    }
    return 'unavailable';
  }
  return sendToken(client, token, language);
}

async function sendToken(
  client: HspClient,
  token: Notifications.DevicePushToken,
  language: PushLanguage,
): Promise<RegisterResult> {
  if (typeof token.data !== 'string' || token.data.length === 0) return 'unavailable';
  try {
    await registerDevice(client, await installationId(), {
      platform: token.type === 'ios' ? 'IOS' : 'ANDROID',
      pushToken: token.data,
      appLanguage: language,
    });
    return 'registered';
  } catch {
    return 'failed';
  }
}

/** The token changed (FCM or APNs rotated it): register again (design 6.3). Returns the stop function. */
export function watchPushToken(client: HspClient, language: () => PushLanguage): () => void {
  const subscription = Notifications.addPushTokenListener((token) => {
    void sendToken(client, token, language());
  });
  return () => subscription.remove();
}

/**
 * AC-7.4: before the logout the phone removes its registration (best effort, at most a few seconds); the server also removes it with
 * the session.
 */
export async function unregisterPush(client: HspClient, waitMs = 5000): Promise<void> {
  const id = await installationIdStore.get();
  if (!id) return;
  await Promise.race([
    unregisterDevice(client, id).catch(() => undefined),
    new Promise<void>((done) => setTimeout(done, waitMs)),
  ]);
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/**
 * AC-7.8 / AC-7.3: the only data of a push is the Inbox item id; anything else (or a bad id) opens nothing. `open=1` tells the item that a push led
 * there: it goes on to the notice (F-008 AC-9.10).
 */
export function pushTarget(response: Notifications.NotificationResponse | null | undefined): string | null {
  const id = response?.notification?.request?.content?.data?.inboxItemId;
  return typeof id === 'string' && UUID.test(id) ? `/notifications/${id.toLowerCase()}?open=1` : null;
}

export interface PushOpen {
  /** True when the person is logged in now. */
  signedIn: () => boolean;
  /** Opens a page of the app (logged in). */
  open: (path: string) => void;
  /** Keeps the page for after the login (the wanted page). */
  remember: (path: string) => void;
}

/**
 * AC-7.3: a tap on a push opens that Inbox item (the item screen marks it read); logged out, the login comes first, then the item.
 * Handles the push that started the app too. Returns the stop function.
 */
export function watchPushTaps(target: PushOpen): () => void {
  const handle = (response: Notifications.NotificationResponse | null | undefined) => {
    const path = pushTarget(response);
    if (!path) return;
    if (target.signedIn()) target.open(path);
    else target.remember(path);
  };
  const subscription = Notifications.addNotificationResponseReceivedListener(handle);
  void Notifications.getLastNotificationResponseAsync()
    .then(handle)
    .catch(() => undefined);
  return () => subscription.remove();
}
