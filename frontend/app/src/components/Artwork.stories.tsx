import type { Meta, StoryObj } from '@storybook/react-vite';
import { useState } from 'react';
import { PageFrame } from './PageFrame';
import { Artwork } from './Artwork';
import { artworkAssets, type ArtworkId } from './artwork-assets';
import { Button } from './Button';

const meta = { title: 'PPDK/Components', parameters: { layout: 'fullscreen' } } satisfies Meta;
export default meta;
type Story = StoryObj<typeof meta>;
function ArtworkGallery() {
  const [revision, setRevision] = useState(0);
  return (
    <PageFrame className="teacher-main">
      <h1>Reference artwork and frame</h1>
      <p>
        Decorative images have empty alternatives. Buttons and state labels keep their own
        accessible names.
      </p>
      <Button onClick={() => setRevision((value) => value + 1)}>Retry pictures</Button>
      <div className="artwork-gallery">
        {(Object.keys(artworkAssets) as ArtworkId[]).map((assetId) => (
          <section className="panel" key={assetId}>
            <h2>{assetId}</h2>
            <div className="row">
              <Artwork key={revision} assetId={assetId} size={24} />
              <Artwork key={'large-' + revision} assetId={assetId} size={144} />
            </div>
          </section>
        ))}
      </div>
    </PageFrame>
  );
}

export const CmpArtworkGallery: Story = { render: () => <ArtworkGallery /> };

function ArtworkSourceHost() {
  const [assetId, setAssetId] = useState<'cup' | 'leaf'>('cup');
  return (
    <PageFrame className="teacher-main">
      <h1>Picture source recovery</h1>
      <Button onClick={() => setAssetId('leaf')}>Use leaf picture</Button>
      <Artwork assetId={assetId} size={24} />
    </PageFrame>
  );
}

export const CmpArtworkSourceRecovery: Story = { render: () => <ArtworkSourceHost /> };
