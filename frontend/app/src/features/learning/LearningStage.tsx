import { useEffect, useState, type ReactNode } from 'react';
import type { DTO, Item } from '../../api/types';
import { Button } from '../../components/Button';
import { Icon, Notice } from '../../components/ui';
import { orderedDisplayChoices } from './display-order';
import { CachedImage } from '../../media/CachedImage';

export type StageCopy = {
  correct: string;
  hintBadge: string;
  selectedBadge: string;
  stepLabel: (step: number) => string;
  stepSelected: (label: string, step: number) => string;
  stepAdd: (label: string) => string;
  stepHeading: (step: number) => string;
  chooseCard: string;
  selectedOrderAria: string;
  hintTitle: string;
  hintBody: (label: string) => string;
  exampleTitle: string;
  doneWithExample: string;
  undoLastCard: string;
  check: string;
};

export type SupportsCopy = {
  replay: string;
  turnOnAndReplay: string;
  help: string;
  helpShown: string;
  breakLabel: string;
};

export const defaultStageCopy: StageCopy = {
  correct: "That's right",
  hintBadge: 'Hint',
  selectedBadge: 'Selected',
  stepLabel: (step) => `Step ${step}`,
  stepSelected: (label, step) => `${label}, selected as step ${step}`,
  stepAdd: (label) => `Add ${label} to the next step`,
  stepHeading: (step) => `Step ${step}`,
  chooseCard: 'Choose a card',
  selectedOrderAria: 'Your selected order',
  hintTitle: 'Here is a little help',
  hintBody: (label) => `Look for ${label}.`,
  exampleTitle: "Let's look at the steps together",
  doneWithExample: 'Done with example',
  undoLastCard: 'Undo last card',
  check: 'Check',
};

export const defaultSupportsCopy: SupportsCopy = {
  replay: 'Replay',
  turnOnAndReplay: 'Turn on & replay',
  help: 'Help',
  helpShown: 'Help shown',
  breakLabel: 'Break',
};

type Props = {
  footerActions?: ReactNode;
  onResourceFailure?: () => void;
  item: Item;
  itemIndex?: number;
  displaySeed?: string;
  optionCount: 2 | 3;
  selected?: string;
  order: string[];
  hinted: boolean;
  demonstrated: boolean;
  terminal: boolean;
  locked?: boolean;
  feedback?: string;
  feedbackSeq?: number;
  copy?: StageCopy;
  onChoose: (id: string) => void;
  onUndo: () => void;
  onCheck: () => void;
  onExampleDone: () => void;
};
function ChoiceCard({
  choice,
  choiceIndex,
  item,
  selected,
  order,
  hinted,
  demonstrated,
  terminal,
  locked,
  feedback,
  copy = defaultStageCopy,
  onChoose,
  onResourceFailure,
}: Props & { choice: DTO['Choice']; choiceIndex: number }) {
  const { isOrder, position, isSelected, resolved, isHint, cardDisabled } = choiceState({
    choice,
    item,
    selected,
    order,
    hinted,
    demonstrated,
    terminal,
    locked,
    feedback,
    copy,
  });
  let accessibleName = choice.label;
  if (isOrder) {
    if (demonstrated) accessibleName = `${copy.stepLabel(choiceIndex + 1)}: ${choice.label}`;
    else if (position >= 0) accessibleName = copy.stepSelected(choice.label, position + 1);
    else accessibleName = copy.stepAdd(choice.label);
  }
  const describedBy =
    [isHint && `choice-hint-${choice.id}`, resolved && `choice-resolved-${choice.id}`]
      .filter(Boolean)
      .join(' ') || undefined;
  return (
    <button
      className={`choice-card ${isSelected ? 'selected' : ''} ${isOrder && position >= 0 ? 'placed' : ''} ${resolved ? 'resolved' : ''} ${isHint ? 'hinted' : ''}`}
      disabled={cardDisabled}
      onClick={() => onChoose(choice.id)}
      aria-label={accessibleName}
      aria-describedby={describedBy}
      aria-pressed={isOrder ? position >= 0 : selected === choice.id}
    >
      {demonstrated && isOrder && <strong className="example-step">{choiceIndex + 1}</strong>}
      <CachedImage url={choice.imageUrl} onFailure={onResourceFailure} />
      <span>{choice.label}</span>
      {isHint && (
        <span id={`choice-hint-${choice.id}`} className="badge hint-badge">
          {copy.hintBadge}
        </span>
      )}
      {position >= 0 && <span className="badge">{copy.selectedBadge}</span>}
      {resolved && <span id={`choice-resolved-${choice.id}`}>{copy.correct}</span>}
    </button>
  );
}
function choiceState({
  choice,
  item,
  selected,
  order,
  hinted,
  demonstrated,
  terminal,
  locked,
  feedback,
  copy = defaultStageCopy,
}: Pick<
  Props,
  | 'item'
  | 'selected'
  | 'order'
  | 'hinted'
  | 'demonstrated'
  | 'terminal'
  | 'locked'
  | 'feedback'
  | 'copy'
> & { choice: DTO['Choice'] }) {
  const isOrder = item.type === 'ORDER_STEPS';
  const position = demonstrated && isOrder ? -1 : order.indexOf(choice.id);
  const isSelected = selected === choice.id || position >= 0;
  const resolved = isResolved(terminal, feedback, selected, choice.id, copy.correct);
  const isHint = isHintedChoice(hinted, item, choice.id);
  return {
    isOrder,
    position,
    isSelected,
    resolved,
    isHint,
    cardDisabled: locked || terminal || demonstrated || (isOrder && position >= 0),
  };
}
function isResolved(
  terminal: boolean,
  feedback: string | undefined,
  selected: string | undefined,
  id: string,
  correctText: string,
) {
  return terminal && feedback === correctText && selected === id;
}
function isHintedChoice(hinted: boolean, item: Item, id: string) {
  return hinted && item.type === 'SELECT_ONE' && id === item.correctChoiceId;
}
export function LearningStage(props: Props) {
  const {
    item,
    itemIndex = 0,
    displaySeed,
    optionCount,
    demonstrated,
    feedback,
    feedbackSeq = 0,
    footerActions,
  } = props;
  const visibleFeedback = Boolean(feedback && !(demonstrated && !props.terminal));
  const [announcedFeedback, setAnnouncedFeedback] = useState(
    visibleFeedback ? (feedback ?? '') : '',
  );
  useEffect(() => {
    if (!visibleFeedback || !feedback) {
      setAnnouncedFeedback('');
      return;
    }
    setAnnouncedFeedback('');
    const timer = setTimeout(() => {
      setAnnouncedFeedback(feedback);
    }, 20);
    return () => clearTimeout(timer);
  }, [visibleFeedback, feedback, feedbackSeq]);
  const choices = orderedDisplayChoices(
    item,
    optionCount,
    displaySeed ?? item.id,
    itemIndex,
    demonstrated,
  );
  return (
    <>
      <h1 className="learner-instruction" tabIndex={-1}>
        {item.instruction}
      </h1>
      <div
        className={`choice-grid ${choices.length === 2 ? 'two' : ''} ${item.type === 'ORDER_STEPS' ? 'order-choices' : ''}`}
      >
        {choices.map((choice, choiceIndex) => (
          <ChoiceCard key={choice.id} choice={choice} choiceIndex={choiceIndex} {...props} />
        ))}
      </div>
      <StageGuidance {...props} />
      <div
        className="sr-only"
        role="status"
        aria-live="polite"
        aria-atomic="true"
        data-feedback-seq={feedbackSeq}
      >
        {announcedFeedback}
      </div>
      {visibleFeedback && feedback && (
        <div className="feedback">
          <Notice title={feedback} tone="neutral" live="none" />
        </div>
      )}
      {footerActions && (
        <div className="learning-footer" data-example={demonstrated || undefined}>
          {footerActions}
          <ExampleAction {...props} />
        </div>
      )}
    </>
  );
}
function StageGuidance(props: Props) {
  return (
    <>
      <OrderSlots {...props} />
      <HintGuidance {...props} />
      <ExampleGuidance {...props} />
      <OrderActions {...props} />
    </>
  );
}
function OrderSlots({
  item,
  demonstrated,
  order,
  copy = defaultStageCopy,
  onResourceFailure,
}: Props) {
  return (
    <>
      {item.type === 'ORDER_STEPS' && !demonstrated && (
        <ol className="order-slots" aria-label={copy.selectedOrderAria}>
          {[0, 1, 2].map((index) => {
            const card = item.cards.find((entry) => entry.id === order[index]);
            return (
              <li className={`order-slot ${card ? 'filled' : ''}`} key={index} aria-live="polite">
                <strong>{copy.stepHeading(index + 1)}</strong>
                {card && <CachedImage url={card.imageUrl} onFailure={onResourceFailure} />}
                <span>{card?.label ?? copy.chooseCard}</span>
              </li>
            );
          })}
        </ol>
      )}
    </>
  );
}
function HintGuidance({ item, hinted, copy = defaultStageCopy }: Props) {
  const answerLabel =
    item.type === 'SELECT_ONE'
      ? (item.choices.find((choice) => choice.id === item.correctChoiceId)?.label ?? '')
      : '';
  return (
    <>
      {hinted && item.type === 'SELECT_ONE' && (
        <div className="feedback" data-surface="S-15" role="status" aria-live="polite">
          <Notice title={copy.hintTitle} tone="neutral" live="none">
            {copy.hintBody(answerLabel)}
          </Notice>
        </div>
      )}
    </>
  );
}
function ExampleGuidance(props: Props) {
  const { item, demonstrated, footerActions, copy = defaultStageCopy } = props;
  return (
    <>
      {demonstrated && item.type === 'ORDER_STEPS' && (
        <div className="feedback" data-surface="S-16" role="status" aria-live="polite">
          <Notice title={copy.exampleTitle} tone="neutral" live="none">
            {item.correctOrder.map((id) => item.cards.find((c) => c.id === id)?.label).join(' → ')}
          </Notice>
          {!footerActions && <ExampleAction {...props} />}
        </div>
      )}
    </>
  );
}
function ExampleAction({
  item,
  demonstrated,
  terminal,
  locked,
  copy = defaultStageCopy,
  onExampleDone,
  footerActions,
}: Props) {
  if (item.type !== 'ORDER_STEPS' || !demonstrated || terminal) return null;
  return (
    <div className={footerActions ? 'example-action' : 'actions example-done'}>
      <Button learner data-example-done onClick={onExampleDone} disabled={locked}>
        {copy.doneWithExample}
      </Button>
    </div>
  );
}
function OrderActions({
  item,
  demonstrated,
  terminal,
  order,
  locked,
  copy = defaultStageCopy,
  onUndo,
  onCheck,
}: Props) {
  return (
    <>
      {item.type === 'ORDER_STEPS' && !terminal && !demonstrated && (
        <div className="actions order-actions">
          <Button learner variant="secondary" disabled={!order.length || locked} onClick={onUndo}>
            {copy.undoLastCard}
          </Button>
          <Button learner disabled={order.length !== 3 || locked} onClick={onCheck}>
            {copy.check}
          </Button>
        </div>
      )}
    </>
  );
}
export function LearningSupports({
  sound,
  soundBusy = false,
  helpUsed,
  disabled,
  breakDisabled = disabled,
  copy = defaultSupportsCopy,
  onReplay,
  onEnableAndReplay,
  onHelp,
  onBreak,
}: {
  sound: boolean;
  soundBusy?: boolean;
  helpUsed: boolean;
  disabled?: boolean;
  breakDisabled?: boolean;
  copy?: SupportsCopy;
  onReplay: () => void;
  onEnableAndReplay?: () => void;
  onHelp: () => void;
  onBreak: () => void;
}) {
  const canTurnOnSound = !sound && Boolean(onEnableAndReplay);
  return (
    <div className="learner-support">
      <Button
        learner
        layout="learner-support"
        variant="secondary"
        onClick={canTurnOnSound ? onEnableAndReplay : onReplay}
        disabled={canTurnOnSound ? disabled || soundBusy : !sound || disabled}
      >
        <Icon name={sound ? 'replay' : 'sound'} size={28} />
        {sound ? copy.replay : copy.turnOnAndReplay}
      </Button>
      <Button
        learner
        layout="learner-support"
        variant="secondary"
        onClick={onHelp}
        disabled={helpUsed || disabled}
      >
        <Icon name="help" size={28} />
        {helpUsed ? copy.helpShown : copy.help}
      </Button>
      <Button
        learner
        layout="learner-support"
        variant="secondary"
        onClick={onBreak}
        disabled={breakDisabled}
      >
        <Icon name="pause" size={28} />
        {copy.breakLabel}
      </Button>
    </div>
  );
}
