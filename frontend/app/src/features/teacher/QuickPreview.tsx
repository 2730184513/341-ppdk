import { ErrorDetails } from '../../components/ErrorDetails';
import { QuickActivityPreview } from '../../components/QuickActivityPreview';
import { api } from '../../api/client';
import { useQuery } from '../../api/useQuery';
import { Button } from '../../components/Button';
import { Notice } from '../../components/ui';

export function QuickPreview({
  activityId,
  version,
  returnTo,
}: {
  activityId: string;
  version: number;
  returnTo?: string;
}) {
  const result = useQuery(`quick:${activityId}:${version}`, () =>
    api.activity(activityId, version),
  );
  return (
    <>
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
      {result.data && <QuickActivityPreview activity={result.data} returnTo={returnTo} />}
    </>
  );
}
