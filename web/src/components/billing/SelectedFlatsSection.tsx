'use client';

import { describeError, useChargeHeadFlats, useSaveChargeHeadFlats, type ChargeHeadDetails } from '@hsp/shared/api';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FlatPicker, type PickedFlat } from '@/components/form/FlatPicker';
import { FormAlert } from '@/components/form/FormAlert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';

/** The flats of a "Selected flats" head, with the units of a Per unit head (AC-7.1, 7.2). */
export function SelectedFlatsSection({ head }: { head: ChargeHeadDetails }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const id = head.id ?? '';
  const view = useChargeHeadFlats(client, id);
  const save = useSaveChargeHeadFlats(client, id);
  const [rows, setRows] = useState<PickedFlat[]>([]);
  const [picking, setPicking] = useState(false);
  const [saved, setSaved] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  const perUnit = head.method === 'PER_UNIT';

  useEffect(() => {
    if (view.data) {
      setRows(
        (view.data.flats ?? []).map((f) => ({
          flatId: f.flatId ?? '',
          label: f.label ?? '',
          ...(f.units !== undefined && f.units !== null ? { units: f.units } : {}),
        })),
      );
    }
  }, [view.data]);

  const unitsOk = (f: PickedFlat) =>
    !perUnit || (Number.isInteger(f.units) && (f.units ?? 0) >= 1 && (f.units ?? 0) <= 99);
  const allOk = rows.every(unitsOk);

  const run = () => {
    setFailure(null);
    setSaved(false);
    save
      .mutateAsync({
        version: view.data?.headVersion ?? head.version ?? 0,
        flats: rows.map((f) => ({ flatId: f.flatId, ...(perUnit ? { units: f.units ?? 1 } : {}) })),
      })
      .then(() => setSaved(true), setFailure);
  };

  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-lg">{t('billing.flats.title')}</CardTitle>
      </CardHeader>
      <CardContent className="flex flex-col gap-3">
        {view.isPending ? (
          <p className="text-muted-foreground">{t('common.loading')}</p>
        ) : rows.length === 0 ? (
          <p className="text-muted-foreground">{t('billing.flats.empty')}</p>
        ) : (
          <ul className="flex flex-col gap-2">
            {rows.map((f) => (
              <li key={f.flatId} className="flex flex-wrap items-center gap-3">
                <span className="min-w-20 font-medium">{f.label}</span>
                {perUnit && (
                  <Input
                    className="w-24"
                    inputMode="numeric"
                    aria-label={t('billing.flats.units', { label: f.label })}
                    aria-invalid={!unitsOk(f)}
                    value={f.units === undefined ? '' : String(f.units)}
                    onChange={(e) => {
                      const n = e.target.value === '' ? undefined : Number(e.target.value);
                      setRows(
                        rows.map((r) =>
                          r.flatId === f.flatId
                            ? { flatId: r.flatId, label: r.label, ...(n === undefined ? {} : { units: n }) }
                            : r,
                        ),
                      );
                    }}
                  />
                )}
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  aria-label={t('billing.flats.remove', { label: f.label })}
                  onClick={() => setRows(rows.filter((r) => r.flatId !== f.flatId))}
                >
                  {t('billing.head.remove')}
                </Button>
              </li>
            ))}
          </ul>
        )}
        {picking && <FlatPicker value={rows} onChange={setRows} withUnits={perUnit} onDone={() => setPicking(false)} />}
        {saved && <FormAlert tone="info">{t('billing.flats.saved')}</FormAlert>}
        {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
        {perUnit && !allOk && <FormAlert>{t('validation.unitsRequired')}</FormAlert>}
        <div className="flex flex-wrap gap-3">
          {!picking && (
            <Button type="button" variant="outline" onClick={() => setPicking(true)}>
              {t('billing.flats.add')}
            </Button>
          )}
          <Button type="button" disabled={!allOk || save.isPending} onClick={run}>
            {t('billing.flats.save')}
          </Button>
        </div>
      </CardContent>
    </Card>
  );
}
