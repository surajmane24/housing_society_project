'use client';

import { useHandlerStep, type HandlerComplaint } from '@hsp/shared/api';
import { COMPLAINT_CATEGORIES } from '@hsp/shared/constants';
import { complaintStatusText } from '@hsp/shared/format';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { ActionDialog } from './ActionDialog';
import { AssignDialog } from './AssignDialog';
import { StepDialog } from './StepDialog';

/** The steps of a handler (US-7, US-8). The buttons are the `actions` of the server; every step carries the state version he saw. */
export function HandlerSteps({ complaint: c }: { complaint: HandlerComplaint }) {
  const { t } = useTranslation();
  const step = useHandlerStep(useHspClient(), c.id);
  const about = { number: c.number, statusText: complaintStatusText(c, t), version: c.stateVersion };
  return (
    <section className="flex flex-col gap-3" aria-labelledby="steps-title" data-testid="handler-steps">
      <h2 id="steps-title" className="text-lg font-semibold">
        {t('complaints.handler.steps')}
      </h2>
      <div className="flex flex-wrap gap-3">
        <AssignDialog complaint={c} />
        <ActionDialog
          {...about}
          allowed={c.actions.start}
          label={t('complaints.handler.start')}
          title={t('complaints.handler.startTitle')}
          text={t('complaints.handler.startText')}
          keepLabel={t('complaints.answer.goBack')}
          buttons={[
            {
              label: t('complaints.handler.start'),
              send: ({ version, key }) => step.mutateAsync({ step: 'start', key, stateVersion: version }),
            },
          ]}
        />
        <StepDialog
          {...about}
          allowed={c.actions.resolve}
          primary
          label={t('complaints.handler.resolve')}
          title={t('complaints.handler.resolveTitle')}
          text={t('complaints.handler.resolveText')}
          reasonLabel={t('complaints.handler.resolveNote')}
          rule="resolutionNote"
          confirmLabel={t('complaints.handler.resolve')}
          onSend={(note, { version, key }) => step.mutateAsync({ step: 'resolve', key, stateVersion: version, note })}
        />
        <StepDialog
          {...about}
          allowed={c.actions.reopen}
          label={t('complaints.handler.reopen')}
          title={t('complaints.handler.reopenTitle')}
          text={t('complaints.handler.reopenText')}
          reasonLabel={t('complaints.handler.reopenReason')}
          rule="reopenReason"
          confirmLabel={t('complaints.handler.reopen')}
          onSend={(reason, { version, key }) =>
            step.mutateAsync({ step: 'reopen', key, stateVersion: version, reason })
          }
        />
        <StepDialog
          {...about}
          allowed={c.actions.workGivenTo}
          label={t('complaints.handler.workGivenTo')}
          title={t('complaints.handler.workGivenTitle')}
          text={t('complaints.handler.onlyCommittee')}
          reasonLabel={t('complaints.fields.workGivenTo')}
          reasonHint={t('complaints.handler.workGivenHint')}
          rule="workGivenTo"
          {...(c.workGivenTo ? { initial: c.workGivenTo } : {})}
          confirmLabel={t('common.save')}
          onSend={(text, { version, key }) =>
            step.mutateAsync({ step: 'workGivenTo', key, stateVersion: version, text })
          }
        />
        <CategoryDialog complaint={c} />
      </div>
    </section>
  );
}

/** AC-8.5: on the web only. */
function CategoryDialog({ complaint: c }: { complaint: HandlerComplaint }) {
  const { t } = useTranslation();
  const step = useHandlerStep(useHspClient(), c.id);
  const [category, setCategory] = useState('');
  const [missing, setMissing] = useState(false);
  const chosen = COMPLAINT_CATEGORIES.find((x) => x === category);
  return (
    <ActionDialog
      allowed={c.actions.changeCategory}
      label={t('complaints.handler.changeCategory')}
      title={t('complaints.handler.categoryTitle')}
      text={t('complaints.handler.categoryText')}
      keepLabel={t('complaints.answer.goBack')}
      number={c.number}
      statusText={complaintStatusText(c, t)}
      version={c.stateVersion}
      onOpen={() => {
        setCategory('');
        setMissing(false);
      }}
      buttons={[
        {
          label: t('complaints.handler.changeCategory'),
          send: ({ version, key }) => {
            setMissing(!chosen);
            return chosen ? step.mutateAsync({ step: 'category', key, stateVersion: version, category: chosen }) : null;
          },
        },
      ]}
    >
      <FormField
        id="new-category"
        label={t('complaints.fields.category')}
        error={missing ? t('validation.required') : undefined}
      >
        {(p) => (
          <NativeSelect
            {...p}
            value={category}
            onChange={(e) => {
              setCategory(e.target.value);
              setMissing(false);
            }}
          >
            <option value="">{t('complaints.form.chooseCategory')}</option>
            {COMPLAINT_CATEGORIES.filter((x) => x !== c.category).map((x) => (
              <option key={x} value={x}>
                {t(`complaintCategory.${x}`)}
              </option>
            ))}
          </NativeSelect>
        )}
      </FormField>
    </ActionDialog>
  );
}
