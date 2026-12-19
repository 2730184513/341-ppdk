import { PageFrame } from '../../components/PageFrame';
import { ErrorDetails } from '../../components/ErrorDetails';
import { useEffect, useRef, useState } from 'react';
import { api } from '../../api/client';
import { useQuery } from '../../api/useQuery';
import type { DTO } from '../../api/types';
import { Button } from '../../components/Button';
import { Icon, Notice } from '../../components/ui';
import { playAudio, stopAudio } from '../../media/audio';
import { registerContentResources } from '../../media/content-cache';
import { isTerminal, replayItem } from '../learning/evidence';
import { LearningStage, LearningSupports } from '../learning/LearningStage';
export function Preview({
  activityId,
  version,
  returnTo,
}: {
  activityId: string;
  version: number;
  returnTo?: string;
}) {
  const result = useQuery(`preview:${activityId}:${version}`, () =>
    api.activity(activityId, version),
  );
  const [index, setIndex] = useState(0);
  const [events, setEvents] = useState<DTO['EvidenceEvent'][]>([]);
  const [order, setOrder] = useState<string[]>([]);
  const [selected, setSelected] = useState<string>();
  const [sound, setSound] = useState(false);
  const [error, setError] = useState('');
  const [paused, setPaused] = useState(false);
  const [finished, setFinished] = useState(false);
  const alive = useRef(true);
  const state = useRef({ index, terminal: false, paused });
  const replaying = useRef(false);
  useEffect(() => {
    alive.current = true;
    return () => {
      alive.current = false;
      stopAudio();
    };
  }, []);
  const activity = result.data;
  useEffect(() => {
    if (activity) registerContentResources(activity.resources);
  }, [activity]);
  const item = activity?.items[index];
  const outcome = item
    ? replayItem(item, { itemId: item.id, visited: true, activeMs: 0, events }, 3)
    : undefined;
  const terminal = outcome ? isTerminal(outcome.outcome) : false;
  state.current = { index, terminal, paused };
  useEffect(() => {
    if (!activity || finished) return;
    document
      .querySelector<HTMLElement>(paused ? '.centered-task h1' : '.learner-instruction')
      ?.focus();
  }, [activity, index, paused, finished]);
  useEffect(() => {
    if (paused || finished) return;
    if (terminal) {
      document.querySelector<HTMLElement>('.learning-advance button')?.focus();
    } else if (outcome?.demonstrated) {
      document.querySelector<HTMLElement>('button[data-example-done]')?.focus();
    }
  }, [terminal, outcome?.demonstrated, paused, finished]);
  const answerCount = events.filter((e) => e.kind === 'ANSWER').length;
  let feedback = answerCount > 0 ? 'Try again' : '';
  if (terminal) {
    if (outcome?.outcome === 'skipped') feedback = 'Question skipped';
    else if (outcome?.demonstrated) feedback = 'Help showed the order';
    else feedback = "That's right";
  }
  function add(
    event: Omit<DTO['SupportEvent'], 'seq'> | { kind: 'ANSWER'; answer: DTO['Answer'] },
  ) {
    if (state.current.terminal || state.current.paused) return;
    // Cancel pending playback before a possibly terminal input.
    if (event.kind !== 'REPLAY') stopAudio();
    setEvents((current) => [
      ...current,
      { ...event, seq: current.length + 1 } as DTO['EvidenceEvent'],
    ]);
  }
  function reset(next = 0) {
    stopAudio();
    setIndex(next);
    setEvents([]);
    setOrder([]);
    setSelected(undefined);
    setPaused(false);
    setError('');
    setFinished(false);
  }
  async function replay(allowEnable = false) {
    if (!item || replaying.current || terminal || paused) return;
    if (!sound) {
      if (!allowEnable) return;
      setSound(true);
    }
    const startedIndex = index;
    replaying.current = true;
    try {
      await playAudio(item.instructionAudioUrl);
      if (
        !alive.current ||
        state.current.index !== startedIndex ||
        state.current.terminal ||
        state.current.paused
      )
        return;
      add({ kind: 'REPLAY' });
    } catch (e) {
      if (!alive.current || (e instanceof DOMException && e.name === 'AbortError')) return;
      setError('Sound could not play. You can continue with pictures and words.');
    } finally {
      replaying.current = false;
    }
  }
  return (
    <PageFrame className={`learner-main ${item?.type === 'ORDER_STEPS' ? 'ordering-attempt' : ''}`}>
      <div className="preview-toolbar" role="toolbar" aria-label="Teacher preview controls">
        <div>
          <strong>Teacher preview</strong>
          <p className="muted">No learner records or rewards saved</p>
        </div>
        {activity && (
          <div className="actions preview-navigation">
            <Button
              variant="quiet"
              aria-label="Previous question"
              disabled={index === 0}
              onClick={() => reset(index - 1)}
            >
              Previous
            </Button>
            <label>
              Preview question
              <select value={index} onChange={(e) => reset(Number(e.target.value))}>
                {activity.items.map((entry, i) => (
                  <option key={entry.id} value={i}>
                    {i + 1} of {activity.itemCount}
                  </option>
                ))}
              </select>
            </label>
            <Button
              variant="secondary"
              aria-label="Next question"
              disabled={index + 1 >= activity.itemCount}
              onClick={() => reset(index + 1)}
            >
              Next
            </Button>
            <Button variant="quiet" aria-label="Reset this question" onClick={() => reset(index)}>
              Reset question
            </Button>
            <Button variant="quiet" onClick={() => reset()}>
              Restart preview
            </Button>
          </div>
        )}
        <a
          className="button quiet"
          href={
            returnTo && /^\/teacher\/students\/[^/?]+\/(handoff|plan)$/.test(returnTo)
              ? returnTo
              : '/teacher/activities'
          }
        >
          Exit preview
        </a>
      </div>
      {result.loading && <p role="status">Loading preview…</p>}
      {result.error && (
        <section className="centered-task">
          <h1>Preview unavailable</h1>
          <Notice
            title="Preview unavailable"
            tone="danger"
            action={<Button onClick={result.reload}>Retry</Button>}
          >
            <ErrorDetails error={result.error} />
          </Notice>
        </section>
      )}
      {activity && item && !finished && (
        <>
          <div className="learner-top">
            <div>
              <p className="learner-activity-title">{activity.title}</p>
              <p className="muted">
                Question {index + 1} of {activity.itemCount} · Version {activity.version}
              </p>
            </div>
          </div>
          {paused ? (
            <div className="centered-task">
              <h1 tabIndex={-1}>Preview paused</h1>
              <p>Preview only. No records saved.</p>
              <Button learner onClick={() => setPaused(false)}>
                Continue preview
              </Button>
            </div>
          ) : (
            <div lang={activity.locale === 'ms' ? 'ms' : undefined}>
              <LearningStage
                item={item}
                itemIndex={index}
                displaySeed={`preview:${activity.id}:${activity.version}`}
                optionCount={3}
                selected={selected}
                order={order}
                hinted={outcome!.hinted}
                demonstrated={outcome!.demonstrated}
                terminal={terminal}
                feedback={feedback}
                feedbackSeq={answerCount}
                onChoose={(id) => {
                  if (item.type === 'SELECT_ONE') {
                    setSelected(id);
                    add({ kind: 'ANSWER', answer: { type: 'SELECT_ONE', selectedChoiceId: id } });
                  } else setOrder((current) => [...current, id]);
                }}
                onUndo={() => setOrder((current) => current.slice(0, -1))}
                onCheck={() =>
                  add({ kind: 'ANSWER', answer: { type: 'ORDER_STEPS', orderedCardIds: order } })
                }
                onExampleDone={() => add({ kind: 'DEMO_COMPLETED' })}
              />
              {terminal && (
                <div className="learning-advance">
                  <Button
                    learner
                    onClick={() => {
                      if (index + 1 < activity.itemCount) reset(index + 1);
                      else {
                        stopAudio();
                        setFinished(true);
                      }
                    }}
                  >
                    {index + 1 < activity.itemCount ? 'Continue' : 'Finish preview'}
                  </Button>
                </div>
              )}
              <div className="learning-skip">
                <Button
                  learner
                  variant="quiet"
                  disabled={terminal}
                  onClick={() => {
                    add({ kind: 'SKIP' });
                    if (index + 1 < activity.itemCount) reset(index + 1);
                    else setFinished(true);
                  }}
                >
                  <Icon name="skip" /> Skip this question
                </Button>
              </div>
              <LearningSupports
                sound={sound}
                helpUsed={outcome!.hinted || outcome!.demonstrated}
                disabled={terminal}
                breakDisabled={false}
                onReplay={() => void replay(false)}
                onEnableAndReplay={() => void replay(true)}
                onHelp={() =>
                  add({ kind: item.type === 'SELECT_ONE' ? 'HINT_REVEALED' : 'DEMO_REVEALED' })
                }
                onBreak={() => {
                  stopAudio();
                  setPaused(true);
                }}
              />
              <div className="learner-bottom-sound">
                <label className="sound-toggle">
                  <Icon name={sound ? 'sound' : 'sound-off'} size={28} />
                  <input
                    type="checkbox"
                    role="switch"
                    checked={sound}
                    onChange={(e) => {
                      setSound(e.target.checked);
                      if (!e.target.checked) stopAudio();
                    }}
                  />
                  Sound: {sound ? 'On' : 'Off'}
                </label>
              </div>
            </div>
          )}
          {error && (
            <Notice title="Sound unavailable" tone="warning" live="alert">
              {error}
            </Notice>
          )}
        </>
      )}
      {finished && (
        <div className="centered-task">
          <h1>Preview finished</h1>
          <p>Nothing was saved. No records or rewards were created.</p>
          <Button onClick={() => reset()}>Restart preview</Button>
        </div>
      )}
    </PageFrame>
  );
}
