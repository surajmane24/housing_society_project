import { ApiError, describeError, describeFailedRead } from '@hsp/shared/api';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { colors } from '@/theme';

/** What could not be loaded, with "Try again" (the twin of the web `LoadFailed`). A broken connection has its own text; anything else says `text`. */
export function LoadFailed({
  error,
  text,
  onRetry,
  testID,
}: {
  error: unknown;
  text: string;
  onRetry: () => void;
  testID: string;
}) {
  const { t } = useTranslation();
  return (
    <View style={styles.block}>
      <FormAlert>
        {error instanceof ApiError && error.isNetworkError
          ? describeError(error, t)
          : describeFailedRead(error, t, text)}
      </FormAlert>
      <Button testID={testID} variant="outline" label={t('common.tryAgain')} onPress={onRetry} />
    </View>
  );
}

/**
 * One part of a screen with its own query: loading, failed or the data (the twin of the web `Loaded`). After a failure the older data are not
 * shown any more: a figure is of this moment or it is not there (F-012 AC-3.10, 3.12).
 */
export function Loaded<T>({
  query,
  failedText,
  retryTestID,
  children,
}: {
  query: { data: T | undefined; isError: boolean; error: unknown; refetch: () => unknown };
  failedText: string;
  retryTestID: string;
  children: (data: T) => ReactNode;
}) {
  const { t } = useTranslation();
  if (query.isError)
    return (
      <LoadFailed testID={retryTestID} error={query.error} text={failedText} onRetry={() => void query.refetch()} />
    );
  if (query.data === undefined)
    return (
      <Text style={styles.muted} accessibilityRole="progressbar">
        {t('common.loading')}
      </Text>
    );
  return <>{children(query.data)}</>;
}

const styles = StyleSheet.create({
  block: { gap: 12, paddingVertical: 12 },
  muted: { color: colors.muted, fontSize: 14 },
});
