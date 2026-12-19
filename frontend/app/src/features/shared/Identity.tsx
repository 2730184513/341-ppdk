import type { ReactNode } from 'react';
import { Artwork } from '../../components/Artwork';
import type { ArtworkId } from '../../components/artwork-assets';

export function Avatar({
  avatarKey = 'AVATAR_1',
  large = false,
}: {
  avatarKey?: string;
  large?: boolean;
}) {
  const assetId = ('avatar-' +
    (['AVATAR_1', 'AVATAR_2'].includes(avatarKey) ? avatarKey.at(-1) : '1')) as ArtworkId;
  return (
    <Artwork
      assetId={assetId}
      size={large ? 72 : 56}
      maxPixelScale={1}
      className={`avatar ${large ? 'large' : ''}`}
    />
  );
}
export function Identity({
  title,
  alias,
  avatarKey,
  subtitle,
  children,
  loading = false,
}: {
  title: string;
  alias?: string;
  avatarKey?: string;
  subtitle?: string;
  children?: ReactNode;
  loading?: boolean;
}) {
  return (
    <div className="identity">
      <div className="identity-main">
        {loading ? (
          <span className="avatar large skeleton-block" aria-hidden="true" />
        ) : (
          alias && <Avatar avatarKey={avatarKey} large />
        )}
        <div>
          <h1 tabIndex={-1}>{title}</h1>
          {(loading || (alias && alias !== title)) && (
            <p className="identity-alias">{loading ? 'Loading profile…' : alias}</p>
          )}
          {subtitle && <p className="muted">{subtitle}</p>}
        </div>
      </div>
      {children}
    </div>
  );
}
