# mobile

Expo (React Native) app for Android and iOS (`@hsp/mobile`).

## Screens (F-002, slice A)

Same screens as the web app, with expo-router. Folder `app/`:

| Route                | Screen                                                  |
| -------------------- | ------------------------------------------------------- |
| `(auth)/login`       | S-1 number, S-2 code (only reachable when logged out)   |
| `(app)/welcome`      | S-3 first login of an invited person                    |
| `(app)/index`        | S-4 home                                                |
| `(app)/profile`      | S-8 own data, log out, log out of all devices           |
| `(app)/status`       | S-9 system status (F-001 starter screen)                |
| `(app)/people/index` | Placeholder behind the permission check (list: slice B) |

`Stack.Protected` in `app/_layout.tsx` and `app/(app)/_layout.tsx` decides which screens exist: logged out, only the login; logged in and invited, only the welcome step.

## Login data on the phone

The renewal token goes only to `expo-secure-store` (Keychain / Keystore, `WHEN_UNLOCKED_THIS_DEVICE_ONLY`), through `src/lib/secureTokenStore.ts`. A test checks that no other storage is used. The short-lived access token stays in memory. **Not proven yet:** the secure store inside Expo Go and on a real phone (checks DC-3 and DC-4, deferred until the web app is complete).

## Checks without a phone

- `pnpm --filter @hsp/mobile test`: jest-expo, every screen with a fake server and an in-memory token store, and the real navigation guards (`src/navigation`).
- `pnpm --filter @hsp/mobile export`: bundles for Android and iOS (CI runs it).
