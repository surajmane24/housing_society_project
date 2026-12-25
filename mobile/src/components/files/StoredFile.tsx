import type { DownloadedFile } from '@hsp/shared/api';
import { isPicture, type FileKindName } from '@hsp/shared/format';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { colors } from '@/theme';
import { AuthImage } from './AuthImage';
import { DownloadButton } from './DownloadButton';

/** One file of a record: a picture is shown; every file can be downloaded; a PDF is only downloaded (the phone twin of the web `StoredFile`). */
export function StoredFile({
  ownerId,
  file,
  number,
  alt,
  name: given,
  notShownText,
  load,
  children,
}: {
  /** The record of the file, for the query cache. */
  ownerId: string;
  file: { id: string; kind: FileKindName; width?: number | undefined; height?: number | undefined };
  /** Its place in the list, from 1. */
  number: number;
  /** What a screen reader says for the picture, when "Picture n" is not enough. */
  alt?: string;
  /** What the file is called, instead of "Picture n". */
  name?: string;
  /** Other words for "cannot be shown right now". */
  notShownText?: string;
  load: () => Promise<DownloadedFile>;
  children?: ReactNode;
}) {
  const { t } = useTranslation();
  const name = given ?? t(isPicture(file.kind) ? 'files.picture' : 'files.pdf', { number });
  return (
    <View style={styles.file} testID={`file-${number}`}>
      <Text style={styles.name}>{name}</Text>
      {isPicture(file.kind) ? (
        <AuthImage
          fileKey={[ownerId, file.id]}
          kind={file.kind}
          load={load}
          alt={alt ?? name}
          width={file.width}
          height={file.height}
          notShownText={notShownText}
        />
      ) : null}
      <DownloadButton
        testID={`download-file-${number}`}
        kind={file.kind}
        label={t('files.downloadNamed', { name })}
        load={load}
        describe={() => notShownText ?? t('files.notShown')}
      />
      {children}
    </View>
  );
}

const styles = StyleSheet.create({
  file: { gap: 8 },
  name: { fontSize: 16, fontWeight: '500', color: colors.text },
});
