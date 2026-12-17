import { useState } from 'react';
import type { Meta, StoryObj } from '@storybook/react-vite';
import { Button } from './Button';
import { Icon } from './Icon';
import { PauseStopGate, type PausePanel } from './PauseStopGate';

const meta: Meta = { title: 'Shared learning controls' };
export default meta;
type Story = StoryObj;
export const Support: Story = {
  render: () => (
    <div style={{ display: 'flex', gap: 12 }}>
      {['replay', 'help', 'pause'].map((icon, i) => (
        <Button
          key={icon}
          learner
          layout="learner-support"
          variant="secondary"
          style={{ flex: '1 1 0' }}
        >
          <Icon name={icon} size={28} />
          {['Replay', 'Help', 'Break'][i]}
        </Button>
      ))}
    </div>
  ),
};
function Gate({ modal, initialOpen = true }: { modal: boolean; initialOpen?: boolean }) {
  const [panel, setPanel] = useState<PausePanel>('pause');
  const [open, setOpen] = useState(initialOpen);
  return (
    <main>
      <h1>Find the cup.</h1>
      <Button onClick={() => setOpen(true)}>Open break</Button>
      {open && (
        <PauseStopGate
          panel={panel}
          disabled={false}
          online
          onPanel={setPanel}
          onContinue={() => setOpen(false)}
          onStop={() => setOpen(false)}
          onTeacher={() => setOpen(false)}
          modal={modal}
          onDismiss={() => setOpen(false)}
          activity={{ id: 'preview', type: 'SELECT_ONE', title: 'Everyday objects' }}
        />
      )}
    </main>
  );
}
export const RecoveryPage: Story = { render: () => <Gate modal={false} /> };
export const PauseModal: Story = { render: () => <Gate modal /> };
export const TriggerModal: Story = { render: () => <Gate modal initialOpen={false} /> };

export const Defaults: Story = {
  render: () => (
    <div>
      <Button
        learner
        onClick={(event) => {
          event.currentTarget.textContent = 'Clicked';
        }}
      >
        Normal
      </Button>
      <Button learner pending>
        Saving
      </Button>
    </div>
  ),
};

function ProofGate({ busy }: { busy: boolean }) {
  const [panel, setPanel] = useState<PausePanel>('stop');
  const [noticeVersion, setNoticeVersion] = useState(0);
  const [open, setOpen] = useState(true);
  return (
    <main>
      <h1>Practice</h1>
      {open && (
        <PauseStopGate
          modal
          panel={panel}
          disabled={busy}
          online
          onPanel={setPanel}
          onContinue={() => setOpen(false)}
          onStop={() => setOpen(false)}
          onTeacher={() => setOpen(false)}
          onDismiss={() => setOpen(false)}
          notice={
            !busy && (
              <div>
                <p>Save failed {noticeVersion}</p>
                <Button learner data-retry-save onClick={() => setNoticeVersion((v) => v + 1)}>
                  Retry saving
                </Button>
                <Button learner onClick={() => setNoticeVersion((v) => v + 1)}>
                  Update notice
                </Button>
              </div>
            )
          }
        />
      )}
    </main>
  );
}
export const BusyModal: Story = { render: () => <ProofGate busy /> };
export const RetryModal: Story = { render: () => <ProofGate busy={false} /> };

export const RecoveryWithNotice: Story = {
  render: () => (
    <PauseStopGate
      panel="pause"
      disabled={false}
      online
      onPanel={() => {}}
      onContinue={() => {}}
      onStop={() => {}}
      onTeacher={() => {}}
      notice={
        <p>Check the connection and try again when you are ready to continue your practice.</p>
      }
      status="Waiting for a retry"
    />
  ),
};
