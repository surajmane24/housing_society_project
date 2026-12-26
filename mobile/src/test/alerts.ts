import { act } from '@testing-library/react-native';
import { Alert } from 'react-native';

/** The questions of the operating system (`confirmAction`, `chooseAction`): call it in `beforeEach`, then press a button of the newest question by its words. */
export function watchAlerts() {
  const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => undefined);
  alert.mockClear();
  return {
    alert,
    answer: (label: string) =>
      act(async () => {
        const button = alert.mock.calls.at(-1)?.[2]?.find((b) => b.text === label);
        if (!button) throw new Error(`no button "${label}"`);
        button.onPress?.();
      }),
  };
}
