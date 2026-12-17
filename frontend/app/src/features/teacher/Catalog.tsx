import { ErrorDetails } from '../../components/ErrorDetails';
import { useState } from 'react';
import { api } from '../../api/client';
import { useQuery } from '../../api/useQuery';
import { Button } from '../../components/Button';
import { ActivityThumbnail, Identity, Notice, Panel, Popover } from '../../components/ui';
import { localeBadge, localeLabel } from '../shared/ActivityPresentation';
import { QuickPreview } from './QuickPreview';
export function Catalog() {
  const result = useQuery('catalog', () => api.activities());
  const [type, setType] = useState('ALL');
  const [locale, setLocale] = useState<'ALL' | 'en' | 'ms'>('ALL');
  const items = result.data?.items.filter(
    (a) => (type === 'ALL' || a.type === type) && (locale === 'ALL' || a.locale === locale),
  );
  return (
    <>
      <Identity
        title="Activity library"
        subtitle="Preview activities, then arrange them from a student workspace."
      >
        <Popover label="Filter activities" surfaceId="S-05">
          <div className="stack">
            <label>
              Activity type
              <select value={type} onChange={(e) => setType(e.target.value)}>
                <option value="ALL">All types</option>
                <option value="SELECT_ONE">Choose a picture</option>
                <option value="ORDER_STEPS">Put in order</option>
              </select>
            </label>
            <label>
              Language
              <select
                value={locale}
                onChange={(e) => setLocale(e.target.value as 'ALL' | 'en' | 'ms')}
              >
                <option value="ALL">All languages</option>
                <option value="en">English (EN)</option>
                <option value="ms">Bahasa Melayu (BM)</option>
              </select>
            </label>
            <Button
              variant="quiet"
              onClick={() => {
                setType('ALL');
                setLocale('ALL');
              }}
            >
              Clear filters
            </Button>
            <p>{items?.length ?? '—'} matching activities</p>
          </div>
        </Popover>
      </Identity>
      <p className="muted">Previews are read only. No learner records or rewards are saved.</p>
      <div className="locale-filter" role="group" aria-label="Filter activities by language">
        {(
          [
            ['ALL', 'All'],
            ['en', 'EN'],
            ['ms', 'BM'],
          ] as const
        ).map(([value, label]) => (
          <Button
            key={value}
            variant="quiet"
            aria-pressed={locale === value}
            onClick={() => setLocale(value)}
          >
            {label}
          </Button>
        ))}
      </div>
      {result.loading && <p role="status">Loading activities…</p>}
      {result.error && (
        <Notice
          tone="danger"
          title="Library unavailable"
          action={<Button onClick={result.reload}>Retry</Button>}
        >
          <ErrorDetails error={result.error} />
        </Notice>
      )}
      <div className="catalog-grid">
        {items?.map((activity) => (
          <Panel key={activity.id} className="activity-card">
            <ActivityThumbnail activity={activity} variant="cover" />
            <div className="activity-card-meta">
              <span className="eyebrow">
                {activity.type === 'ORDER_STEPS' ? 'PUT IN ORDER' : 'CHOOSE ONE'}
              </span>
              <span
                className="badge locale-badge"
                aria-label={`Language: ${localeLabel(activity.locale)}`}
              >
                {localeBadge(activity.locale)}
              </span>
            </div>
            <h2>{activity.title}</h2>
            <p className="muted">
              {activity.itemCount} items · {localeLabel(activity.locale)} · Version{' '}
              {activity.version}
            </p>
            <Popover label={`Preview ${activity.title}`} surfaceId="S-06">
              <QuickPreview activityId={activity.id} version={activity.version} />
            </Popover>
          </Panel>
        ))}
      </div>
      {items?.length === 0 && (
        <Panel>
          <div className="empty">
            <h2>No matching activities</h2>
            <Button
              onClick={() => {
                setType('ALL');
                setLocale('ALL');
              }}
            >
              Clear filters
            </Button>
          </div>
        </Panel>
      )}
    </>
  );
}
