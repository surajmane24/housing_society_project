'use client';

import { useFlats, useWings } from '@hsp/shared/api';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { SearchFilter } from '@/components/list/FilterBar';
import { Pagination } from '@/components/list/Pagination';
import { Button } from '@/components/ui/button';

export interface PickedFlat {
  flatId: string;
  label: string;
  units?: number;
}

/**
 * Choose flats from the society's flats: search, wing, 50 per page, a checkbox per flat. Reusable (F-004 selected flats; later
 * for any "for these flats" feature). `withUnits` gives a new flat 1 unit. Picks stay when the search or the page changes.
 */
export function FlatPicker({
  value,
  onChange,
  withUnits = false,
  onDone,
}: {
  value: PickedFlat[];
  onChange: (flats: PickedFlat[]) => void;
  withUnits?: boolean;
  onDone?: () => void;
}) {
  const { t } = useTranslation();
  const client = useHspClient();
  const [search, setSearch] = useState('');
  const [wingId, setWingId] = useState('');
  const [page, setPage] = useState(0);
  const wings = useWings(client, { size: 100, sort: 'code,asc' });
  const flats = useFlats(client, {
    ...(search ? { search } : {}),
    ...(wingId ? { wingId } : {}),
    page,
    size: 50,
    sort: 'label,asc',
  });
  const chosen = new Set(value.map((f) => f.flatId));

  const toggle = (id: string, label: string) => {
    if (chosen.has(id)) onChange(value.filter((f) => f.flatId !== id));
    else onChange([...value, { flatId: id, label, ...(withUnits ? { units: 1 } : {}) }]);
  };

  return (
    <div className="flex flex-col gap-3 rounded-md border p-3" data-testid="flat-picker">
      <h3 className="font-medium">{t('billing.flats.pickerTitle')}</h3>
      <div className="grid gap-3 sm:grid-cols-2">
        <SearchFilter
          id="picker-search"
          label={t('billing.flats.search')}
          value={search}
          onChange={(v) => {
            setSearch(v);
            setPage(0);
          }}
        />
        <FormField id="picker-wing" label={t('billing.flats.wing')}>
          {(p) => (
            <NativeSelect
              {...p}
              value={wingId}
              onChange={(e) => {
                setWingId(e.target.value);
                setPage(0);
              }}
            >
              <option value="">{t('common.all')}</option>
              {(wings.data?.items ?? []).map((w) => (
                <option key={w.id} value={w.id}>
                  {w.code}
                </option>
              ))}
            </NativeSelect>
          )}
        </FormField>
      </div>
      {flats.isPending ? (
        <p className="text-muted-foreground">{t('common.loading')}</p>
      ) : (
        <ul className="grid max-h-72 gap-1 overflow-y-auto sm:grid-cols-2">
          {(flats.data?.items ?? []).map((f) => (
            <li key={f.id}>
              <label className="flex items-center gap-2 py-1 text-sm">
                <input
                  type="checkbox"
                  className="size-4"
                  checked={chosen.has(f.id)}
                  aria-label={t('billing.flats.choose', { label: f.label })}
                  onChange={() => toggle(f.id, f.label)}
                />
                {f.label}
              </label>
            </li>
          ))}
        </ul>
      )}
      {flats.data && <Pagination page={page} size={50} totalItems={flats.data.totalItems} onPage={setPage} />}
      <div className="flex items-center justify-between gap-3">
        <span className="text-muted-foreground text-sm">{t('billing.flats.chosen', { count: value.length })}</span>
        {onDone && (
          <Button type="button" variant="outline" onClick={onDone}>
            {t('billing.flats.done')}
          </Button>
        )}
      </div>
    </div>
  );
}
