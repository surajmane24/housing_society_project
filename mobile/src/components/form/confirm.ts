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
