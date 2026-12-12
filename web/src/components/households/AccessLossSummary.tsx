'use client';

import { describeError, useEndPreview, type EndPreviewInput } from '@hsp/shared/api';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';

/**
 * "These people lose access to HSP" (S-15, design 3.4 end-preview): asked from the server before the confirm button of a transfer,
 * a move-out or an end. Nothing is saved by looking.
 */
export function AccessLossSummary({ flatId, input }: { flatId: string; input: EndPreviewInput | null }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const preview = useEndPreview(client, flatId, input);
  if (!input) return null;
  if (preview.isPending) return <p className="text-muted-foreground text-sm">{t('households.access.loading')}</p>;
  if (!preview.data) {
    return <FormAlert>{preview.error ? describeError(preview.error, t) : t('households.access.loadFailed')}</FormAlert>;
  }
  const losing = preview.data.losingAccess;
  return (
    <div className="rounded-md border p-3" data-testid="access-loss">
      {losing.length === 0 ? (
        <p className="text-sm">{t('households.access.none')}</p>
      ) : (
        <>
          <p className="font-medium">{t('households.access.loseTitle')}</p>
          <ul className="my-2 list-disc pl-5">
            {losing.map((p) => (
              <li key={p.memberId}>{p.name}</li>
            ))}
          </ul>
          <p className="text-muted-foreground text-sm">{t('households.access.loseText')}</p>
        </>
      )}
    </div>
  );
}
