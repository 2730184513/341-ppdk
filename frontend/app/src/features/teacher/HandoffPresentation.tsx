import { Icon } from '../../components/Icon';

export function Stepper({ step }: { step: 1 | 2 }) {
  return (
    <ol className="stepper">
      <li aria-current={step === 1 ? 'step' : undefined}>
        <span className={step === 2 ? 'checked' : ''}>
          {step === 2 ? <Icon name="check" /> : '1'}
        </span>
        Prepare
      </li>
      <li aria-current={step === 2 ? 'step' : undefined}>
        <span>2</span>Review
      </li>
    </ol>
  );
}
export type Check = {
  label: string;
  state: 'waiting' | 'checking' | 'ready' | 'failed';
  detail?: string;
};
export function Checklist({ checks }: { checks: Check[] }) {
  return (
    <ul className="checklist" aria-live="polite">
      {checks.map((check) => (
        <li key={check.label}>
          <span className={`check-icon ${check.state}`}>
            {check.state === 'checking' && <span className="spinner" aria-hidden="true" />}
            {check.state !== 'checking' && (
              <Icon name={{ ready: 'check', failed: 'warning', waiting: 'device' }[check.state]} />
            )}
          </span>
          <div>
            <strong>{check.label}</strong>
            <p className="muted">
              {check.detail ??
                {
                  waiting: 'Not started',
                  checking: 'Checking…',
                  ready: 'Passed',
                  failed: 'Needs attention',
                }[check.state]}
            </p>
          </div>
        </li>
      ))}
    </ul>
  );
}
