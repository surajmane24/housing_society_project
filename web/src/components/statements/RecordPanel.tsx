'use client';

import {
  changedSummary,
  describeError,
  newRequestKey,
  useAfterRecordRun,
  useMatchStatement,
  useNextRecordStep,
  useRecordRunNow,
  useRecordSummary,
  useStartRecordRun,
  type BankStatement,
  type RecordLineResult,
  type RecordRun,
  type RecordSummary,
} from '@hsp/shared/api';
import { formatInr } from '@hsp/shared/format';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { FormDialog } from '@/components/form/FormDialog';
import { Button } from '@/components/ui/button';

/** `NEXT`: one step after the other; `STOPPED`: a person says when it goes on; `DONE`: no line waits any more. */
interface Recording {
  run: RecordRun;
  phase: 'NEXT' | 'STOPPED' | 'DONE';
  /** The last step got no answer, or was refused. */
  error?: unknown;
  /** Why lines were not recorded, by reason, over all steps. */
  reasons: Record<string, number>;
  /** The fault of the last step kept its line from being recorded; otherwise nothing is said about the line (deviation 26). */
  lineFailed?: boolean;
}

const reasonOf = (r: RecordLineResult) => (r.reason === 'PAYMENT_RULE' && r.code ? `errors.${r.code}` : r.reason!);

/** The record run of a statement: figures, one confirmation, steps one after the other (US-7). Nothing is asked again by itself after a stop or an error. */
function useRecording(statementId: string) {
  const client = useHspClient();
  const match = useMatchStatement(client);
  const summary = useRecordSummary(client);
  const start = useStartRecordRun(client);
  const step = useNextRecordStep(client);
  const now = useRecordRunNow(client);
  const readAgain = useAfterRecordRun();
  const [asked, setAsked] = useState<RecordSummary | null>(null);
  const [refused, setRefused] = useState<unknown>(null);
  const [preparing, setPreparing] = useState(false);
  const [recording, setRecording] = useState<Recording | null>(null);
  /** One key for one confirmation; the same press again after a broken connection keeps it, so there is one run. */
  const key = useRef('');
  const here = useRef(true);
  useEffect(() => {
    here.current = true;
    return () => {
      here.current = false;
    };
  }, []);

  const ask = async () => {
    setRefused(null);
    setRecording(null);
    setPreparing(true);
    try {
      await match.mutateAsync(statementId); // the payments of this moment count (AC-4.7)
      const figures = await summary.mutateAsync(statementId);
      key.current = newRequestKey();
      if (figures.payments > 0) setAsked(figures);
    } catch (e) {
      setRefused(e);
    } finally {
      setPreparing(false);
    }
  };

  const goOn = async (from: Recording) => {
    let at: Recording = { run: from.run, reasons: from.reasons, phase: 'NEXT' };
    setRecording(at);
    while (here.current && at.phase === 'NEXT') {
      try {
        let run = await step.mutateAsync(at.run.id);
        const reasons = { ...at.reasons };
        for (const r of run.results)
          if (r.outcome === 'FAILED' && r.reason) reasons[reasonOf(r)] = (reasons[reasonOf(r)] ?? 0) + 1;
        const { stopped, results } = run;
        // after a fault the figures are read once more: the line may be recorded all the same
        if (stopped === 'LINE_FAULT') run = { ...(await now.mutateAsync(run.id).catch(() => run)), stopped };
        at = {
          run,
          reasons,
          phase: run.finished ? 'DONE' : stopped ? 'STOPPED' : 'NEXT',
          lineFailed: results.some((r) => r.reason === 'SERVER_FAULT'),
        };
      } catch (error) {
        at = { run: at.run, reasons: at.reasons, phase: 'STOPPED', error };
      }
      if (here.current) setRecording(at);
    }
    readAgain();
  };

  const confirm = async () => {
    if (!asked) return;
    setRefused(null);
    try {
      const run = await start.mutateAsync({
        id: statementId,
        key: key.current,
        input: { payments: asked.payments, total: asked.total, stamp: asked.stamp },
      });
      setAsked(null);
      const first: Recording = { run, reasons: {}, phase: 'NEXT' };
      if (run.finished) {
        setRecording({ ...first, phase: 'DONE' });
        readAgain();
      } else void goOn(first);
    } catch (e) {
      setRefused(e);
      const figures = changedSummary(e);
      if (figures) {
        // other figures are another confirmation
        key.current = newRequestKey();
        setAsked(figures);
      }
    }
  };

  return {
    asked,
    refused,
    recording,
    preparing,
    starting: start.isPending,
    ask,
    confirm,
    cancel: () => {
      setAsked(null);
      setRefused(null);
    },
    goOn,
    close: () => setRecording(null),
  };
}

/** What is ready, "Record" with its question, the progress and the result. `onRunning`: the lines cannot be changed meanwhile. */
export function RecordPanel({
  statement,
  onRunning,
}: {
  statement: BankStatement;
  onRunning: (running: boolean) => void;
}) {
  const { t } = useTranslation();
  const r = useRecording(statement.id);
  const running = r.recording?.phase === 'NEXT' || r.starting;
  useEffect(() => onRunning(running), [running, onRunning]);
  const flats = (count: number) => t('statements.record.flats', { count });
  const { ready } = statement;
  const phase = r.recording?.phase;
  const unanswered = phase === 'STOPPED';
  const box = useRef<HTMLElement>(null);
  const before = useRef(phase);
  // the button that was pressed goes away with each phase: who works with the keyboard stays here and does not start again at the top
  useEffect(() => {
    if (before.current !== phase && document.activeElement === document.body)
      box.current?.focus({ preventScroll: true });
    before.current = phase;
  }, [phase]);

  return (
    <section
      ref={box}
      tabIndex={-1}
      className="flex flex-col gap-3 rounded-md border p-4 outline-none"
      data-testid="record-panel"
    >
      {!r.recording || r.recording.phase === 'DONE' ? (
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="min-w-0 text-sm">
            <p className="font-medium" data-testid="ready">
              {ready.payments > 0
                ? t('statements.record.ready', {
                    count: ready.payments,
                    total: formatInr(ready.total),
                    flats: flats(ready.flats),
                  })
                : t('statements.record.none')}
            </p>
            {ready.needReference > 0 && <p>{t('statements.record.needReference', { count: ready.needReference })}</p>}
          </div>
          <Button disabled={ready.payments === 0 || r.preparing} onClick={() => void r.ask()}>
            {t('statements.record.button')}
          </Button>
        </div>
      ) : null}
      {r.preparing && (
        <p role="status" className="text-sm">
          {t('statements.screen.checking')}
        </p>
      )}
      {Boolean(r.refused) && !r.asked && <FormAlert>{describeError(r.refused, t)}</FormAlert>}
      {r.asked && (
        <FormDialog
          title={t('statements.record.title')}
          text={t('statements.record.confirm', {
            count: r.asked.payments,
            total: formatInr(r.asked.total),
            flats: flats(r.asked.flats),
          })}
          confirmLabel={t('statements.record.confirmButton')}
          busy={r.starting}
          blocked={r.asked.payments === 0}
          failure={r.refused ? describeError(r.refused, t) : undefined}
          onConfirm={() => void r.confirm()}
          onClose={r.cancel}
        />
      )}
      {r.recording && <RunState recording={r.recording} />}
      {r.recording && r.recording.phase !== 'NEXT' && (
        <div className="flex flex-wrap gap-2">
          {unanswered && <Button onClick={() => void r.goOn(r.recording!)}>{t('statements.run.continue')}</Button>}
          <Button variant="outline" onClick={r.close}>
            {t('common.close')}
          </Button>
        </div>
      )}
    </section>
  );
}

function RunState({ recording: { run, phase, error, reasons, lineFailed } }: { recording: Recording }) {
  const { t } = useTranslation();
  const progress = t('statements.record.progress', { done: run.recordedPayments, all: run.payments });
  const stopText =
    run.stopped === 'LINE_FAULT'
      ? t(`statements.run.stopped.${lineFailed ? 'LINE_FAULT' : 'FAULT'}`)
      : t('statements.run.stopped.BILLING_BUSY');
  return (
    <div className="flex flex-col gap-2 text-sm" data-testid="run">
      <h2 className="text-base font-semibold" role="status">
        {t(
          phase === 'NEXT'
            ? 'statements.run.title'
            : phase === 'STOPPED'
              ? 'statements.run.stoppedTitle'
              : 'statements.run.finishedTitle',
        )}
      </h2>
      {phase !== 'DONE' && (
        <>
          <progress
            className="accent-primary h-3 w-full"
            aria-label={t('statements.run.title')}
            max={run.lines}
            value={run.lines - run.remaining}
          />
          <p role="status">{progress}</p>
        </>
      )}
      {phase === 'NEXT' && <p className="text-muted-foreground">{t('statements.run.keepOpen')}</p>}
      {phase === 'STOPPED' &&
        (error ? (
          <FormAlert>
            {describeError(error, t)} {t('statements.run.stopped.BROKEN')}
          </FormAlert>
        ) : (
          <FormAlert tone="info">{stopText}</FormAlert>
        ))}
      {phase !== 'NEXT' && (
        <>
          {/* three different things: recorded, not possible, and lines that somebody else dealt with meanwhile (14.6) */}
          <p className="font-medium" data-testid="run-recorded">
            {t('statements.record.recorded', { count: run.recordedPayments, total: formatInr(run.recordedTotal) })}
          </p>
          {run.failedLines > 0 && (
            <div data-testid="run-failed">
              <p>{t('statements.run.failedLines', { count: run.failedLines })}</p>
              <ul className="list-disc pl-5">
                {Object.entries(reasons).map(([reason, count]) => (
                  <li key={reason}>
                    {t('statements.run.reasonCount', {
                      reason: t(
                        reason.startsWith('errors.')
                          ? [`${reason}`, 'statements.failure.PAYMENT_RULE']
                          : `statements.failure.${reason}`,
                      ),
                      count,
                    })}
                  </li>
                ))}
              </ul>
            </div>
          )}
          {run.changedLines > 0 && (
            <p data-testid="run-changed">{t('statements.run.changedLines', { count: run.changedLines })}</p>
          )}
          {run.otherLines > 0 && (
            <p data-testid="run-other">{t('statements.run.otherLines', { count: run.otherLines })}</p>
          )}
        </>
      )}
    </div>
  );
}
