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
import { StyleSheet, Text, View } from 'react-native';
import { ChoiceField } from '@/components/form/ChoiceField';
import { FormAlert } from '@/components/form/FormAlert';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';
import { Heading } from './ComplaintParts';
import { StepPanel, TextStep, type StepAbout } from './StepPanel';

/**
 * The steps of a handler on the phone (US-7, US-8): assign, start, resolve. The buttons are the `actions` of the server; every step carries the state
 * version he saw. "Reopen", "Work given to", the category and taking things away are on the web (requirements section 6, design 6.4).
 */
export function HandlerSteps({ complaint: c }: { complaint: HandlerComplaint }) {
  const { t } = useTranslation();
  const step = useHandlerStep(useHspClient(), c.id);
  const about = { number: c.number, statusText: complaintStatusText(c, t), version: c.stateVersion };
  return (
    <View style={styles.all} testID="handler-steps">
      <Heading text={t('complaints.handler.steps')} />
      <AssignStep complaint={c} about={about} />
      <StepPanel
        {...about}
        testID="step-start"
        allowed={c.actions.start}
        label={t('complaints.handler.start')}
        title={t('complaints.handler.startTitle')}
        text={t('complaints.handler.startText')}
        send={({ version, key }) => step.mutateAsync({ step: 'start', key, stateVersion: version })}
      />
      <TextStep
        {...about}
        testID="step-resolve"
        allowed={c.actions.resolve}
        primary
        label={t('complaints.handler.resolve')}
        title={t('complaints.handler.resolveTitle')}
        text={t('complaints.handler.resolveText')}
        reasonLabel={t('complaints.handler.resolveNote')}
        rule="resolutionNote"
        onSend={(note, { version, key }) => step.mutateAsync({ step: 'resolve', key, stateVersion: version, note })}
      />
    </View>
  );
}

/** Who looks after a complaint (US-7): one of the people the server names now, "Assign to me", or nobody. */
function AssignStep({ complaint: c, about }: { complaint: HandlerComplaint; about: StepAbout }) {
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
  return (
    <StepPanel
      {...about}
      testID="step-assign"
      allowed={c.actions.assign}
      label={t('complaints.handler.assign')}
      title={t('complaints.handler.assignTitle')}
      text={t('complaints.handler.assignText')}
      onOpen={() => {
        setAsked(true);
        setPerson('');
        setMissing(false);
        // a person may have lost the role since the last time
        if (asked) void people.refetch();
      }}
      others={[
        // also for an assignee who is no handler any more: the server still names him
        ...(c.assignee || c.wasAssignedTo
          ? [
              {
                testID: 'unassign',
                label: t('complaints.handler.unassign'),
                send: (seen: Seen) => assign(null, seen),
              },
            ]
          : []),
        ...(me && c.assignee?.memberId !== me
          ? [
              {
                testID: 'assign-to-me',
                label: t('complaints.handler.assignToMe'),
                send: (seen: Seen) => assign(me, seen),
              },
            ]
          : []),
      ]}
      send={(seen) => {
        setMissing(person === '');
        return person === '' ? null : assign(person, seen);
      }}
    >
      {people.isError ? (
        <FormAlert>{describeFailedRead(people.error, t, t('complaints.handler.peopleFailed'))}</FormAlert>
      ) : null}
      {people.isPending ? (
        <Text style={styles.muted} accessibilityRole="progressbar">
          {t('common.loading')}
        </Text>
      ) : null}
      <ChoiceField
        testID="assign-person"
        label={t('complaints.handler.assignPerson')}
        chooseLabel={t('complaints.handler.choosePerson')}
        changeLabel={t('common.change')}
        options={(people.data ?? [])
          .filter((p) => p.memberId !== c.assignee?.memberId)
          .map((p) => ({ value: p.memberId, label: p.name }))}
        value={person}
        error={missing ? t('validation.required') : undefined}
        onChange={(memberId) => {
          setPerson(memberId);
          setMissing(false);
        }}
      />
    </StepPanel>
  );
}

const styles = StyleSheet.create({ all: { gap: 12 }, muted: { color: colors.muted, fontSize: 14 } });
