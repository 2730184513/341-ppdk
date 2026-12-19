import type { Activity } from '../api/types';
import { CachedImage } from '../media/CachedImage';
import { registerContentResources } from '../media/content-cache';
import { visibleChoices } from '../features/learning/evidence';
import { localeBadge, localeLabel } from '../features/shared/ActivityPresentation';
/** Exact supplied version. This preview never constructs personal evidence or marks readiness. */
export function QuickActivityPreview({
  activity,
  optionCount = 3,
  returnTo,
}: {
  activity: Activity;
  optionCount?: 2 | 3;
  returnTo?: string;
}) {
  registerContentResources(activity.resources);
  const item = activity.items[0];
  const choices = item.type === 'SELECT_ONE' ? visibleChoices(item, optionCount) : item.cards;
  const contentLang = activity.locale === 'ms' ? 'ms' : undefined;
  return (
    <div className="stack">
      <div>
        <div className="activity-row-heading">
          <h3>{activity.title}</h3>
          <span
            className="badge locale-badge"
            aria-label={`Language: ${localeLabel(activity.locale)}`}
          >
            {localeBadge(activity.locale)}
          </span>
        </div>
        <p className="muted">
          Version {activity.version} ·{' '}
          {activity.type === 'SELECT_ONE' ? 'Choose a picture' : 'Put in order'} ·{' '}
          {localeLabel(activity.locale)} · {activity.itemCount} items
        </p>
      </div>
      <p lang={contentLang}>{item.instruction}</p>
      <div className="preview-thumbnails" lang={contentLang}>
        {choices.map((choice) => (
          <figure key={choice.id}>
            <CachedImage url={choice.imageUrl} />
            <figcaption>{choice.label}</figcaption>
          </figure>
        ))}
      </div>
      <p className="muted">Read only. No personal records or rewards saved.</p>
      <a
        className="button primary"
        href={`/teacher/activities/${activity.id}/versions/${activity.version}/preview${returnTo ? '?returnTo=' + encodeURIComponent(returnTo) : ''}`}
      >
        Open full preview
      </a>
    </div>
  );
}
