// The phone-only modules, replaced for every test. A test that needs another answer mocks the module itself.
jest.mock('expo-localization', () => ({ getLocales: () => [{ languageCode: 'en' }] }));
jest.mock('expo-constants', () => ({
  __esModule: true,
  default: { expoConfig: { version: '0.1.0', hostUri: '192.168.1.5:8081' } },
}));
// F-010 slice C: push on the phone. Nothing is asked or sent in tests; src/lib/push.test.ts sets the answers it needs.
jest.mock('expo-notifications', () => ({
  AndroidImportance: { DEFAULT: 3, HIGH: 4 },
  setNotificationChannelAsync: jest.fn(() => Promise.resolve(null)),
  getPermissionsAsync: jest.fn(() => Promise.resolve({ granted: false, canAskAgain: false, status: 'denied' })),
  requestPermissionsAsync: jest.fn(() => Promise.resolve({ granted: false, canAskAgain: false, status: 'denied' })),
  getDevicePushTokenAsync: jest.fn(() => Promise.reject(new Error('no push in tests'))),
  addPushTokenListener: jest.fn(() => ({ remove: jest.fn() })),
  addNotificationResponseReceivedListener: jest.fn(() => ({ remove: jest.fn() })),
  getLastNotificationResponseAsync: jest.fn(() => Promise.resolve(null)),
}));
