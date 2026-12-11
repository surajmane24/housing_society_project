// The phone-only modules, replaced for every test. A test that needs another answer mocks the module itself.
jest.mock('expo-localization', () => ({ getLocales: () => [{ languageCode: 'en' }] }));
jest.mock('expo-constants', () => ({
  __esModule: true,
  default: { expoConfig: { version: '0.1.0', hostUri: '192.168.1.5:8081' } },
}));
