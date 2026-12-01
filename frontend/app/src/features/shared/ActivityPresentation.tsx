import type { ReactNode } from 'react';
import type { Activity, DTO } from '../../api/types';
import { Icon } from '../../components/Icon';

export function ActivityThumbnail({
  activity,
  variant = 'compact',
}: {
  activity: Pick<Activity, 'id' | 'type'>;
  variant?: 'compact' | 'cover';
}) {
  let artwork = 'cup';
  if (activity.id === 'quantity-one-five') artwork = 'numbers';
  if (activity.type === 'ORDER_STEPS') artwork = 'sunrise';
  return (
    <span
      className={`activity-thumbnail ${variant === 'cover' ? 'activity-cover' : ''}`}
      aria-hidden="true"
    >
      <Icon name={artwork} size={variant === 'cover' ? 128 : 40} />
    </span>
  );
}
export function ActivityRow({
  activity,
  children,
  index,
}: {
  activity: DTO['ActivitySummary'];
  children?: ReactNode;
  index?: number;
}) {
  return (
    <div className="activity-row">
      {index !== undefined && <span className="step-number">{index + 1}</span>}
      <ActivityThumbnail activity={activity} />
      <div className="grow">
        <h3>{activity.title}</h3>
        <p className="muted">
          Version {activity.version} · {activity.itemCount} items ·{' '}
          {activity.type === 'ORDER_STEPS' ? 'Put in order' : 'Choose a picture'}
        </p>
      </div>
      {children}
    </div>
  );
}
