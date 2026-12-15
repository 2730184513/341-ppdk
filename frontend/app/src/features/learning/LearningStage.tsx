import type { ReactNode } from 'react';
import type { DTO, Item } from '../../api/types';
import { Button } from '../../components/Button';
import { Icon, Notice } from '../../components/ui';
import { visibleChoices } from './evidence';
import { CachedImage } from '../../media/CachedImage';
type Props = {
  footerActions?: ReactNode;
  onResourceFailure?: () => void;
  item: Item;
  optionCount: 2 | 3;
  selected?: string;
  order: string[];
  hinted: boolean;
  demonstrated: boolean;
  terminal: boolean;
  locked?: boolean;
  feedback?: string;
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
  });
  return (
    <button
      className={`choice-card ${isSelected ? 'selected' : ''} ${isOrder && position >= 0 ? 'placed' : ''} ${resolved ? 'resolved' : ''} ${isHint ? 'hinted' : ''}`}
      disabled={cardDisabled}
      onClick={() => onChoose(choice.id)}
      aria-label={isOrder ? `Add ${choice.label} to the next step` : choice.label}
      aria-pressed={isOrder ? position >= 0 : selected === choice.id}
    >
      {demonstrated && isOrder && <strong className="example-step">{choiceIndex + 1}</strong>}
      <CachedImage url={choice.imageUrl} onFailure={onResourceFailure} />
      <span>{choice.label}</span>
      {isHint && <span className="badge hint-badge">Hint</span>}
      {position >= 0 && <span className="badge">Selected</span>}
      {resolved && <span>That's right</span>}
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
}: Pick<
  Props,
  'item' | 'selected' | 'order' | 'hinted' | 'demonstrated' | 'terminal' | 'locked' | 'feedback'
> & { choice: DTO['Choice'] }) {
  const isOrder = item.type === 'ORDER_STEPS';
  const position = demonstrated && isOrder ? -1 : order.indexOf(choice.id);
  const isSelected = selected === choice.id || position >= 0;
  const resolved = isResolved(terminal, feedback, selected, choice.id);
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
) {
  return terminal && (feedback === "That's right" || feedback === 'Well done!') && selected === id;
}
function isHintedChoice(hinted: boolean, item: Item, id: string) {
  return hinted && item.type === 'SELECT_ONE' && id === item.correctChoiceId;
}
export function LearningStage(props: Props) {
  const { item, optionCount, demonstrated, feedback, footerActions } = props;
  let choices: DTO['Choice'][];
  if (item.type === 'SELECT_ONE') choices = visibleChoices(item, optionCount);
  else if (demonstrated)
    choices = item.correctOrder.flatMap((id) => item.cards.filter((card) => card.id === id));
  else choices = item.cards;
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
      {feedback && !(demonstrated && !props.terminal) && (
        <div className="feedback" role="status">
          <Notice title={feedback} tone="neutral" />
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
function OrderSlots({ item, demonstrated, order, onResourceFailure }: Props) {
  return (
    <>
      {item.type === 'ORDER_STEPS' && !demonstrated && (
        <ol className="order-slots" aria-label="Your selected order">
          {[0, 1, 2].map((index) => {
            const card = item.cards.find((entry) => entry.id === order[index]);
            return (
              <li className={`order-slot ${card ? 'filled' : ''}`} key={index} aria-live="polite">
                <strong>Step {index + 1}</strong>
                {card && <CachedImage url={card.imageUrl} onFailure={onResourceFailure} />}
                <span>{card?.label ?? 'Choose a card'}</span>
              </li>
            );
          })}
        </ol>
      )}
    </>
  );
}
function HintGuidance({ item, hinted }: Props) {
  return (
    <>
      {hinted && item.type === 'SELECT_ONE' && (
        <div className="feedback" data-surface="S-15">
          <Notice title="Here is a little help" tone="neutral">
            Look for {item.choices.find((choice) => choice.id === item.correctChoiceId)?.label}.
          </Notice>
        </div>
      )}
    </>
  );
}
function ExampleGuidance(props: Props) {
  const { item, demonstrated, footerActions } = props;
  return (
    <>
      {demonstrated && item.type === 'ORDER_STEPS' && (
        <div className="feedback" data-surface="S-16">
          <Notice title="Let's look at the steps together" tone="neutral">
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
  onExampleDone,
  footerActions,
}: Props) {
  if (item.type !== 'ORDER_STEPS' || !demonstrated || terminal) return null;
  return (
    <div className={footerActions ? 'example-action' : 'actions example-done'}>
      <Button learner onClick={onExampleDone} disabled={locked}>
        Done with example
      </Button>
    </div>
  );
}
function OrderActions({ item, demonstrated, terminal, order, locked, onUndo, onCheck }: Props) {
  return (
    <>
      {item.type === 'ORDER_STEPS' && !terminal && !demonstrated && (
        <div className="actions order-actions">
          <Button learner variant="secondary" disabled={!order.length || locked} onClick={onUndo}>
            Undo last card
          </Button>
          <Button learner disabled={order.length !== 3 || locked} onClick={onCheck}>
            Check
          </Button>
        </div>
      )}
    </>
  );
}
export function LearningSupports({
  sound,
  helpUsed,
  disabled,
  breakDisabled = disabled,
  onReplay,
  onHelp,
  onBreak,
}: {
  sound: boolean;
  helpUsed: boolean;
  disabled?: boolean;
  breakDisabled?: boolean;
  onReplay: () => void;
  onHelp: () => void;
  onBreak: () => void;
}) {
  return (
    <>
      <div className="learner-support">
        <Button
          learner
          layout="learner-support"
          variant="secondary"
          onClick={onReplay}
          disabled={!sound || disabled}
        >
          <Icon name="replay" size={28} />
          {sound ? 'Replay' : 'Sound off'}
        </Button>
        <Button
          learner
          layout="learner-support"
          variant="secondary"
          onClick={onHelp}
          disabled={helpUsed || disabled}
        >
          <Icon name="help" size={28} />
          {helpUsed ? 'Help shown' : 'Help'}
        </Button>
        <Button
          learner
          layout="learner-support"
          variant="secondary"
          onClick={onBreak}
          disabled={breakDisabled}
        >
          <Icon name="pause" size={28} />
          Break
        </Button>
      </div>
      {!sound && (
        <p className="muted sound-hint">
          Use the Sound switch above to listen. Pictures and words are ready.
        </p>
      )}
    </>
  );
}
