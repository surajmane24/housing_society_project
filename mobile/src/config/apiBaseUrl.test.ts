import { resolveApiBaseUrl } from './apiBaseUrl';

describe('resolveApiBaseUrl', () => {
  it('prefers the env variable', () =>
    expect(resolveApiBaseUrl({ env: 'https://api.example.com', hostUri: '1.2.3.4:8081' })).toBe(
      'https://api.example.com',
    ));
  it('uses the LAN host that serves the bundle (real phone)', () =>
    expect(resolveApiBaseUrl({ env: undefined, hostUri: '192.168.1.5:8081', os: 'ios' })).toBe(
      'http://192.168.1.5:8080',
    ));
  it('uses 10.0.2.2 on an Android emulator without a host', () =>
    expect(resolveApiBaseUrl({ env: undefined, os: 'android' })).toBe('http://10.0.2.2:8080'));
  it('falls back to localhost elsewhere', () =>
    expect(resolveApiBaseUrl({ env: undefined, os: 'ios' })).toBe('http://localhost:8080'));
});
