import { PageFrame } from '../../components/PageFrame';
import { ErrorDetails } from '../../components/ErrorDetails';
import { useEffect, useRef, useState } from 'react';
import { api } from '../../api/client';
import { useQuery } from '../../api/useQuery';
import type { DTO } from '../../api/types';
import { Button } from '../../components/Button';
import { Notice } from '../../components/ui';
import { playAudio, stopAudio } from '../../media/audio';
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
  const item = activity?.items[index];
  const outcome = item
    ? replayItem(item, { itemId: item.id, visited: true, activeMs: 0, events }, 3)
    : undefined;
  const terminal = outcome ? isTerminal(outcome.outcome) : false;
  state.current = { index, terminal, paused };
  let feedback = events.some((e) => e.kind === 'ANSWER') ? 'Try again' : '';
  if (terminal) feedback = outcome?.outcome === 'skipped' ? 'Question skipped' : 'Well done!';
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
  async function replay() {
    if (!item || !sound || replaying.current || terminal || paused) return;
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
    <PageFrame className="learner-main">
      <div className="preview-toolbar" aria-label="Teacher preview controls">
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
        <Notice
          title="Preview unavailable"
          tone="danger"
          action={<Button onClick={result.reload}>Retry</Button>}
        >
          <ErrorDetails error={result.error} />
        </Notice>
      )}
      {activity && item && !finished && (
        <>
          <div className="learner-top">
            <div>
              <h2>{activity.title}</h2>
              <p className="muted">
                Question {index + 1} of {activity.itemCount} · Version {activity.version}
              </p>
            </div>
            <label className="check-label">
              <input
                type="checkbox"
                checked={sound}
                onChange={(e) => {
                  setSound(e.target.checked);
                  if (!e.target.checked) stopAudio();
                }}
              />
              Sound: {sound ? 'On' : 'Off'}
            </label>
          </div>
          {paused ? (
            <div className="centered-task">
              <h1>Preview paused</h1>
              <p>Preview only. No records saved.</p>
              <Button learner onClick={() => setPaused(false)}>
                Continue preview
              </Button>
            </div>
          ) : (
            <>
              <LearningStage
                item={item}
                optionCount={3}
                selected={selected}
                order={order}
                hinted={outcome!.hinted}
                demonstrated={outcome!.demonstrated}
                terminal={terminal}
                feedback={feedback}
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
              <LearningSupports
                sound={sound}
                helpUsed={outcome!.hinted || outcome!.demonstrated}
                disabled={terminal}
                breakDisabled={false}
                onReplay={() => void replay()}
                onHelp={() =>
                  add({ kind: item.type === 'SELECT_ONE' ? 'HINT_REVEALED' : 'DEMO_REVEALED' })
                }
                onBreak={() => {
                  stopAudio();
                  setPaused(true);
                }}
              />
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
                Skip this question
              </Button>
              {terminal && (
                <div className="actions between">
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
            </>
          )}
          {error && (
            <Notice title="Sound unavailable" tone="warning">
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
