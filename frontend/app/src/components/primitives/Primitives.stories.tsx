import type { Meta, StoryObj } from '@storybook/react-vite';
import { useState } from 'react';
import { PageFrame } from '../PageFrame';
import { Button } from '../Button';
import { Dialog, Popover } from './overlays';
import { Identity } from '../../features/shared/Identity';
import { Notice } from './Notice';
import { SettingsSummary } from '../../features/shared/SettingsSummary';
import { settings } from '../../../.storybook/fixtures';

const meta = { title: 'PPDK/Components', parameters: { layout: 'fullscreen' } } satisfies Meta;
export default meta;
type Story = StoryObj<typeof meta>;
export const Cmp07ActionBar: Story = {
  render: () => (
    <PageFrame className="teacher-main stack">
      <div className="row">
        <Button>Start learning</Button>
        <Button variant="secondary">Back</Button>
      </div>
      <div className="stack">
        <div className="row">
          <Button disabled aria-describedby="start-unavailable">
            Start learning
          </Button>
          <Button pending>Starting…</Button>
        </div>
        <p id="start-unavailable">Prepare the required resources before starting learning.</p>
      </div>
      <div className="row">
        <Button learner>Continue</Button>
        <Button learner variant="secondary">
          Help
        </Button>
        <Button learner variant="quiet">
          Skip
        </Button>
      </div>
    </PageFrame>
  ),
};

export const Cmp10FeedbackAndSaving: Story = {
  render: () => (
    <PageFrame className="teacher-main stack">
      <Notice title="Try again" tone="neutral">
        Choose another picture when you are ready.
      </Notice>
      <Notice title="Saving on this device…" tone="info">
        Wait for this change to be saved.
      </Notice>
      <Notice title="Saved on this device" tone="success">
        This is separate from confirmation by the Mock service.
      </Notice>
      <Notice title="Not saved yet" tone="warning" action={<Button learner>Retry saving</Button>}>
        Keep this page open. An adult can help.
      </Notice>
    </PageFrame>
  ),
};

function OverlayHost({ initial }: { initial?: boolean }) {
  const [drawer, setDrawer] = useState<boolean | undefined>(initial);
  return (
    <PageFrame className="teacher-main">
      <Identity title="Learning supports" />
      <div className="row">
        <Button onClick={() => setDrawer(false)}>Open dialog</Button>
        <Button variant="secondary" onClick={() => setDrawer(true)}>
          Open drawer
        </Button>
        <Popover label="Read-only quick view">
          <p>Only this learning session. Changes to the profile apply next time.</p>
        </Popover>
      </div>
      {drawer !== undefined && (
        <Dialog
          drawer={drawer}
          title="Review this learning session"
          onClose={() => setDrawer(undefined)}
        >
          <SettingsSummary settings={settings} />
          <div className="actions">
            <Button data-safe variant="secondary" onClick={() => setDrawer(undefined)}>
              Keep learning supports
            </Button>
          </div>
        </Dialog>
      )}
    </PageFrame>
  );
}

export const Cmp15OverlayContainers: Story = { render: () => <OverlayHost /> };

export const Cmp15Modal: Story = { render: () => <OverlayHost initial={false} /> };

export const Cmp15Drawer: Story = { render: () => <OverlayHost initial={true} /> };

export const Cmp15InlineDisclosure: Story = {
  render: () => (
    <PageFrame className="teacher-main">
      <details className="disclosure" open>
        <summary>Original frozen evidence</summary>
        <p>Read only. Opening and closing does not change the recorded facts.</p>
      </details>
    </PageFrame>
  ),
};
