import { useState } from 'react';
import { artworkAssets, type ArtworkId } from './artwork-assets';

export function Artwork({
  assetId,
  size = 24,
  alt = '',
  className = '',
  maxPixelScale = 2,
}: {
  assetId: ArtworkId;
  size?: number;
  alt?: string;
  className?: string;
  maxPixelScale?: number;
}) {
  const asset = artworkAssets[assetId];
  const renderedSize = Math.min(size, asset.width / maxPixelScale, asset.height / maxPixelScale);
  const [failedSource, setFailedSource] = useState<string>();
  if (failedSource === asset.src)
    return (
      <span
        className={`artwork-fallback ${className}`}
        data-artwork-error={assetId}
        role={alt ? 'img' : undefined}
        aria-label={alt || undefined}
        aria-hidden={alt ? undefined : true}
        style={{ width: renderedSize, height: renderedSize }}
      >
        {alt}
      </span>
    );
  return (
    <img
      key={assetId}
      src={asset.src}
      width={renderedSize}
      height={renderedSize}
      style={{ width: renderedSize, height: renderedSize }}
      alt={alt}
      className={`artwork ${className}`}
      data-artwork={assetId}
      onError={() => setFailedSource(asset.src)}
      onLoad={() => setFailedSource(undefined)}
    />
  );
}
