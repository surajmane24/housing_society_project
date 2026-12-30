'use client';

import {
  useComplaintHandlers,
  useHandlerStep,
  useMe,
  type HandlerComplaint,
  type Seen,
  describeFailedRead,
} from '@hsp/shared/api';
import { complaintStatusText } from '@hsp/shared/format';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { ActionDialog } from './ActionDialog';

/** Who looks after a complaint (US-7): one of the people the server names now, "Assign to me", or nobody. */
export function AssignDialog({ complaint: c }: { complaint: HandlerComplaint }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data?.memberId;
  const step = useHandlerStep(client, c.id);
  const [asked, setAsked] = useState(false);
  const people = useComplaintHandlers(client, asked);
  const [person, setPerson] = useState('');
  const [missing, setMissing] = useState(false);
  const assign = (memberId: string | null, { version, key }: Seen) =>
    step.mutateAsync({ step: 'assign', key, stateVersion: version, memberId });
  const others = (people.data ?? []).filter((p) => p.memberId !== c.assignee?.memberId);

  return (
    <ActionDialog
      allowed={c.actions.assign}
      label={t('complaints.handler.assign')}
      title={t('complaints.handler.assignTitle')}
      text={t('complaints.handler.assignText')}
      keepLabel={t('complaints.answer.goBack')}
      number={c.number}
      statusText={complaintStatusText(c, t)}
      version={c.stateVersion}
      onOpen={() => {
        setAsked(true);
        setPerson('');
        setMissing(false);
        // a person may have lost the role since the last time
        if (asked) void people.refetch();
      }}
      buttons={[
        // also for an assignee who is no handler any more: the server still names him
        ...(c.assignee || c.wasAssignedTo
          ? [{ label: t('complaints.handler.unassign'), send: (seen: Seen) => assign(null, seen) }]
          : []),
        ...(me && c.assignee?.memberId !== me
          ? [{ label: t('complaints.handler.assignToMe'), send: (seen: Seen) => assign(me, seen) }]
          : []),
        {
          label: t('complaints.handler.assign'),
          send: (seen: Seen) => {
            setMissing(person === '');
            return person === '' ? null : assign(person, seen);
          },
        },
      ]}
    >
      {people.isError && (
        <FormAlert>{describeFailedRead(people.error, t, t('complaints.handler.peopleFailed'))}</FormAlert>
      )}
      <FormField
        id="assign-person"
        label={t('complaints.handler.assignPerson')}
        error={missing ? t('validation.required') : undefined}
      >
        {(p) => (
          <NativeSelect
            {...p}
            value={person}
            disabled={people.isPending}
            onChange={(e) => {
              setPerson(e.target.value);
              setMissing(false);
            }}
          >
            <option value="">{people.isPending ? t('common.loading') : t('complaints.handler.choosePerson')}</option>
            {others.map((h) => (
              <option key={h.memberId} value={h.memberId}>
                {h.name}
              </option>
            ))}
          </NativeSelect>
        )}
      </FormField>
    </ActionDialog>
  );
}
