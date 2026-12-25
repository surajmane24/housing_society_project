import { useFilePicture, type DownloadedFile } from '@hsp/shared/api';
import type { PictureKind } from '@hsp/shared/format';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Image, Modal, Pressable, ScrollView, StyleSheet, Text, useWindowDimensions, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { Button } from '@/components/form/Button';
import { colors, spacing } from '@/theme';

const ZOOM = 2.5;

/**
 * A stored picture, fetched with the login of the person and kept only in memory (the phone twin of the web `AuthImage`). A tap opens it on the
 * whole screen, where it can be made 2.5 times larger and moved, so a bill can be read (F-007 AC-2.6). When it cannot be loaded the place says so.
 */
export function AuthImage({
  fileKey,
  kind,
  load,
  alt,
  width,
  height,
  notShownText,
}: {
  fileKey: readonly string[];
  kind: PictureKind;
  load: () => Promise<DownloadedFile>;
  alt: string;
  /** The size of the picture in pixels, for its shape. */
  width?: number | undefined;
  height?: number | undefined;
  /** Other words for "cannot be shown right now". */
  notShownText?: string | undefined;
}) {
  const { t } = useTranslation();
  const picture = useFilePicture(fileKey, kind, load);
  const screen = useWindowDimensions();
  const [open, setOpen] = useState(false);
  const [large, setLarge] = useState(false);

  if (picture.isPending)
    return (
      <Text style={styles.muted} accessibilityRole="progressbar">
        {t('files.loading')}
      </Text>
    );
  if (!picture.data)
    return (
      <Text style={styles.error} accessibilityRole="alert">
        {notShownText ?? t('files.notShown')}
      </Text>
    );

  const shape = width && height ? width / height : 1;
  const across = screen.width * (large ? ZOOM : 1);
  const source = { uri: picture.data };
  return (
    <>
      <Pressable
        testID={`picture-${fileKey.at(-1)}`}
        accessibilityRole="imagebutton"
        accessibilityLabel={t('files.enlarge', { name: alt })}
        onPress={() => setOpen(true)}
      >
        <Image source={source} style={[styles.picture, { aspectRatio: shape }]} resizeMode="contain" />
      </Pressable>
      <Modal visible={open} animationType="fade" onRequestClose={() => setOpen(false)}>
        <SafeAreaView style={styles.full}>
          <View style={styles.bar}>
            <Button
              testID="picture-zoom"
              variant="outline"
              label={t(large ? 'files.fit' : 'files.zoom')}
              onPress={() => setLarge(!large)}
            />
            <Button
              testID="picture-close"
              variant="outline"
              label={t('common.close')}
              onPress={() => {
                setOpen(false);
                setLarge(false);
              }}
            />
          </View>
          <ScrollView contentContainerStyle={styles.grow}>
            <ScrollView horizontal contentContainerStyle={styles.grow}>
              <Image
                testID="picture-full"
                accessibilityLabel={alt}
                source={source}
                style={{ width: across, height: across / shape }}
                resizeMode="contain"
              />
            </ScrollView>
          </ScrollView>
        </SafeAreaView>
      </Modal>
    </>
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  error: { color: colors.danger, fontSize: 14 },
  picture: { width: '100%', maxHeight: 480, borderRadius: 8, backgroundColor: colors.soft },
  full: { flex: 1, backgroundColor: colors.surface },
  bar: { flexDirection: 'row', justifyContent: 'space-between', padding: spacing.md, gap: spacing.sm },
  grow: { flexGrow: 1 },
});
