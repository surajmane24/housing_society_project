'use client';

import {
  ApiError,
  describeError,
  useConfirmProposals,
  useFlats,
  useProposals,
  type ConfirmItem,
  type Proposal,
} from '@hsp/shared/api';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextField } from '@/components/form/TextField';
import { Pagination } from '@/components/list/Pagination';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

type Choice = { flatId: string; label: string };

/**
 * S-16 (US-10): the people of F-002 with a resident role and no flat link, each with the flat that matches the old text. The admin
 * confirms one, all of the page, or picks the flat by hand. Confirming changes no access (AC-10.2).
 */
export function LinkResidentsScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const [page, setPage] = useState(0);
  const proposals = useProposals(client, page);
  const confirm = useConfirmProposals(client);
  const [chosen, setChosen] = useState<Record<string, Choice>>({});
  const [households, setHouseholds] = useState<Record<string, ConfirmItem['household']>>({});
  const [failure, setFailure] = useState<unknown>(null);
  const [done, setDone] = useState<number | null>(null);

  const itemFor = (p: Proposal): ConfirmItem | null => {
    const flat =
      chosen[p.memberId] ?? (p.proposedFlat ? { flatId: p.proposedFlat.id, label: p.proposedFlat.label } : null);
    if (!flat) return null;
    return {
      memberId: p.memberId,
      memberVersion: p.memberVersion,
      flatId: flat.flatId,
      relation: p.proposedRelation,
      household: households[p.memberId] ?? p.proposedHousehold,
    };
  };
  const send = (items: ConfirmItem[]) => {
    setFailure(null);
    setDone(null);
    confirm.mutateAsync({ items }).then((r) => {
      setDone(r.linked);
      setChosen({});
    }, setFailure);
  };

  const rows = proposals.data?.items ?? [];
  const ready = rows.map(itemFor).filter((i): i is ConfirmItem => i !== null);
  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t('linkResidents.title')}</h1>
      <p className="text-muted-foreground">{t('linkResidents.intro')}</p>
      {proposals.isPending && <p className="text-muted-foreground">{t('common.loading')}</p>}
      {!proposals.isPending && !proposals.data && (
        <>
          <FormAlert>{proposals.error ? describeError(proposals.error, t) : t('linkResidents.loadFailed')}</FormAlert>
          <Button variant="outline" className="self-start" onClick={() => void proposals.refetch()}>
            {t('common.tryAgain')}
          </Button>
        </>
      )}
      {done !== null && <FormAlert tone="info">{t('linkResidents.done', { count: done })}</FormAlert>}
      {failure !== null && (
        <FormAlert>
          {failure instanceof ApiError && failure.code === 'CONCURRENT_MODIFICATION' ? (
            <>
              {t('linkResidents.conflict')}{' '}
              <button type="button" className="underline underline-offset-4" onClick={() => window.location.reload()}>
                {t('linkResidents.reload')}
              </button>
            </>
          ) : (
            describeError(failure, t)
          )}
        </FormAlert>
      )}
      {proposals.data && rows.length === 0 && <p data-testid="link-empty">{t('linkResidents.empty')}</p>}
      {rows.length > 0 && (
        <>
          <div className="flex flex-wrap gap-3">
            <Button disabled={ready.length === 0 || confirm.isPending} onClick={() => send(ready)}>
              {t('linkResidents.confirmAll')}
            </Button>
          </div>
          <ul className="flex flex-col gap-3">
            {rows.map((p) => (
              <ProposalRow
                key={p.memberId}
                proposal={p}
                choice={chosen[p.memberId]}
                household={households[p.memberId] ?? p.proposedHousehold}
                onChoose={(c) => setChosen((s) => ({ ...s, [p.memberId]: c }))}
                onHousehold={(h) => setHouseholds((s) => ({ ...s, [p.memberId]: h }))}
                onConfirm={() => {
                  const item = itemFor(p);
                  if (item) send([item]);
                }}
                busy={confirm.isPending}
              />
            ))}
          </ul>
          <Pagination
            page={page}
            size={proposals.data?.size ?? 20}
            totalItems={proposals.data?.totalItems ?? 0}
            onPage={setPage}
          />
        </>
      )}
    </section>
  );
}

function ProposalRow({
  proposal: p,
  choice,
  household,
  onChoose,
  onHousehold,
  onConfirm,
  busy,
}: {
  proposal: Proposal;
  choice: Choice | undefined;
  household: ConfirmItem['household'];
  onChoose: (c: Choice) => void;
  onHousehold: (h: ConfirmItem['household']) => void;
  onConfirm: () => void;
  busy: boolean;
}) {
  const { t } = useTranslation();
  const flat = choice ?? (p.proposedFlat ? { flatId: p.proposedFlat.id, label: p.proposedFlat.label } : null);
  const label = p.legacyFlatLabel ?? '';
  return (
    <li>
      <Card data-testid={`proposal-${p.memberId}`}>
        <CardContent className="flex flex-col gap-3">
          <div className="flex flex-wrap items-baseline gap-x-4 gap-y-1">
            <span className="font-medium">{p.name}</span>
            <span className="text-muted-foreground text-sm whitespace-nowrap">{p.maskedMobile}</span>
            <span className="text-sm">{p.roles.map((r) => t(`roles.${r}`)).join(', ')}</span>
          </div>
          <p className="text-sm">
            {p.legacyFlatLabel ? t('linkResidents.notLinked', { label }) : t('linkResidents.noLabel')}
            {!p.proposedFlat && p.matchCount === 0 && p.legacyFlatLabel
              ? ` · ${t('linkResidents.noMatch', { label })}`
              : ''}
            {p.matchCount > 1 ? ` · ${t('linkResidents.manyMatch', { count: p.matchCount, label })}` : ''}
          </p>
          {p.droppedRoles.length > 0 && (
            <p className="text-sm">
              {t('linkResidents.dropped', { roles: p.droppedRoles.map((r) => t(`roles.${r}`)).join(', ') })}
            </p>
          )}
          <div className="flex flex-wrap items-end gap-3">
            {flat ? (
              <p className="font-medium" data-testid="proposed-flat">
                {flat.label}
              </p>
            ) : null}
            <FlatPicker
              id={`pick-${p.memberId}`}
              label={flat ? t('linkResidents.chooseFlat') : t('linkResidents.searchFlat')}
              onChoose={onChoose}
            />
            {p.proposedRelation === 'FAMILY' && (
              <label className="flex flex-col gap-1 text-sm">
                {t('linkResidents.household')}
                <NativeSelect
                  value={household}
                  onChange={(e) => onHousehold(e.target.value as ConfirmItem['household'])}
                >
                  <option value="OWNER">{t('households.form.householdOwner')}</option>
                  <option value="TENANT">{t('households.form.householdTenant')}</option>
                </NativeSelect>
              </label>
            )}
            <Button disabled={!flat || busy} onClick={onConfirm} aria-label={`${t('linkResidents.confirm')} ${p.name}`}>
              {t('linkResidents.confirm')}
            </Button>
          </div>
        </CardContent>
      </Card>
    </li>
  );
}

/** Search a flat by its label and pick it (the flat list asks the server; at most five answers). */
function FlatPicker({ id, label, onChoose }: { id: string; label: string; onChoose: (c: Choice) => void }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const [text, setText] = useState('');
  const results = useFlats(client, { search: text.trim(), size: 5 }, text.trim().length >= 1);
  return (
    <div className="flex min-w-48 flex-col gap-1">
      <TextField
        id={id}
        label={label}
        placeholder={t('linkResidents.flatPlaceholder')}
        value={text}
        autoComplete="off"
        maxLength={30}
        onChange={(e) => setText(e.target.value)}
      />
      {text.trim().length >= 1 && results.data && results.data.items.length === 0 && (
        <p className="text-muted-foreground text-sm">{t('linkResidents.noFlatFound')}</p>
      )}
      <div className="flex flex-wrap gap-1">
        {(results.data?.items ?? []).map((f) => (
          <Button
            key={f.id}
            type="button"
            size="sm"
            variant="outline"
            onClick={() => {
              onChoose({ flatId: f.id, label: f.label });
              setText('');
            }}
          >
            {f.label}
          </Button>
        ))}
      </div>
    </div>
  );
}
