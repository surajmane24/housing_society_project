import { Alert } from 'react-native';

/** "Are you sure?" before a step that cannot easily be undone: the phone twin of the web `ConfirmDialog`. */
export function confirmAction(o: {
  title: string;
  text: string;
  confirmLabel: string;
  cancelLabel: string;
  onConfirm: () => void;
}) {
  Alert.alert(o.title, o.text, [
    { text: o.cancelLabel, style: 'cancel' },
    { text: o.confirmLabel, onPress: o.onConfirm },
  ]);
}

/** One of two ways to do something, or none (Android shows at most three buttons). */
export function chooseAction(o: {
  title: string;
  choices: [{ label: string; onPress: () => void }, { label: string; onPress: () => void }];
  cancelLabel: string;
}) {
  Alert.alert(
    o.title,
    undefined,
    [{ text: o.cancelLabel, style: 'cancel' }, ...o.choices.map(({ label, onPress }) => ({ text: label, onPress }))],
    { cancelable: true },
  );
}
