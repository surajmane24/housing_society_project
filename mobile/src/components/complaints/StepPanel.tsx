import {
  complaintTextError,
  describeComplaintError,
  isComplaintChanged,
  useComplaintStep,
  type Seen,
} from '@hsp/shared/api';
import { checkComplaintText, COMPLAINT_TEXTS, type ComplaintText } from '@hsp/shared/validation';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { colors } from '@/theme';

/** What a step has to know of the complaint. */
export interface StepAbout {
  number: number;
  /** Its status now, as words. */
  statusText: string;
  /** `statusVersion` for the raiser, `stateVersion` for a handler (design 0.7). */
  version: number;
}

interface StepProps extends StepAbout {
  testID: string;
  /** The server lets the person do it now (`actions`). */
  allowed: boolean;
  /** The button that opens the question, and the last button in it. */
  label: string;
  primary?: boolean;
  title: string;
  text: string;
}

/**
 * A step on a complaint with a question before it, the phone twin of the web `ActionDialog`. The button is there while the server allows the step; an open
 * panel stays open with what was filled in, also when the step is not possible any more, and says why.
 */
export function StepPanel({
  testID,
  allowed,
  label,
  primary = false,
  title,
  text,
  number,
  statusText,
  version,
  children,
  typed = Boolean(children),
  others = [],
  onOpen,
  send,
}: StepProps & {
  /** What the person fills in. Without it the panel is only a question. */
  children?: ReactNode;
  /** The panel has something the person filled in. */
  typed?: boolean;
  /** More ways out of the question, above the main one. */
  others?: { testID: string; label: string; send: (seen: Seen) => Promise<unknown> }[];
  onOpen?: () => void;
  /** Gives null when something has to be corrected first. */
  send: (seen: Seen) => Promise<unknown> | null;
}) {
  const { t } = useTranslation();
  const step = useComplaintStep(version);
  const { open, failure } = step;
  if (!open)
    return allowed ? (
      <Button
        testID={testID}
        variant={primary ? 'primary' : 'outline'}
        label={label}
        onPress={() => {
          step.start();
          onOpen?.();
        }}
      />
    ) : null;
  const refusal = [
    describeComplaintError(failure, t, number),
    ...(isComplaintChanged(failure)
      ? [
          t('complaints.changedNow', { status: statusText }),
          ...(typed ? [t('complaints.changedKept')] : []),
          t('complaints.changedLook'),
        ]
      : []),
  ].join(' ');
  return (
    <View style={styles.panel} testID={`${testID}-panel`}>
      <Text style={styles.title} accessibilityRole="header">
        {title}
      </Text>
      <Text style={styles.text}>{text}</Text>
      {children}
      {failure !== null ? <FormAlert>{refusal}</FormAlert> : null}
      {others.map((o) => (
        <Button
          key={o.testID}
          testID={o.testID}
          variant="outline"
          label={o.label}
          disabled={step.blocked}
          onPress={() => void step.press(o.send)}
        />
      ))}
      <Button testID={`${testID}-send`} label={label} disabled={step.blocked} onPress={() => void step.press(send)} />
      <Button
        testID={`${testID}-back`}
        variant="outline"
        label={t('complaints.answer.goBack')}
        disabled={step.busy}
        onPress={step.close}
      />
    </View>
  );
}

/** A step that takes one text: "not solved", withdraw, resolve. */
export function TextStep({
  rule,
  reasonLabel,
  onSend,
  ...step
}: StepProps & {
  rule: ComplaintText;
  reasonLabel: string;
  onSend: (text: string, seen: Seen) => Promise<unknown>;
}) {
  const { t } = useTranslation();
  const [typed, setTyped] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  return (
    <StepPanel
      {...step}
      onOpen={() => setProblem(null)}
      send={(seen) => {
        const { value, error } = checkComplaintText(rule, typed);
        setProblem(error);
        return value === null ? null : onSend(value, seen).then(() => setTyped(''));
      }}
    >
      <TextField
        testID={`${step.testID}-text`}
        label={reasonLabel}
        multiline={COMPLAINT_TEXTS[rule].lineBreaks}
        value={typed}
        error={problem ? complaintTextError(rule, problem, t) : undefined}
        onChangeText={(value) => {
          setTyped(value);
          setProblem(null);
        }}
      />
    </StepPanel>
  );
}

const styles = StyleSheet.create({
  panel: { borderWidth: 2, borderColor: colors.primary, borderRadius: 12, padding: 16, gap: 12 },
  title: { fontSize: 18, fontWeight: '600', color: colors.text },
  text: { fontSize: 14, color: colors.text },
});
