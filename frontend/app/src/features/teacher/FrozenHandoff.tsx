import { Button } from '../../components/Button';
import { QuickActivityPreview } from '../../components/QuickActivityPreview';
import { ActivityRow, Panel, Popover, SettingsSummary } from '../../components/ui';
import type { LocalContext } from '../../storage/database';

/** A read-only rendering of the frozen bundle; it does not manage preparation or activation. */
export function FrozenHandoff({
  local,
  locked,
  studentId,
}: {
  local: LocalContext;
  locked: boolean;
  studentId: string;
}) {
  return (
    <div className="two-column">
      <Panel title="Frozen activities">
        {local.bundle.activities.map((activity, index) => (
          <ActivityRow key={activity.id} activity={activity} index={index}>
            {locked ? (
              <Button variant="secondary" disabled aria-label={`Preview ${activity.title}`}>
                Preview
              </Button>
            ) : (
              <Popover label="Preview" ariaLabel={`Preview ${activity.title}`} surfaceId="S-06">
                <QuickActivityPreview
                  activity={activity}
                  optionCount={local.bundle.settings.optionCount}
                  returnTo={`/teacher/students/${studentId}/handoff`}
                />
              </Popover>
            )}
          </ActivityRow>
        ))}
      </Panel>
      <Panel title="This learning session">
        <SettingsSummary settings={local.bundle.settings} variant="compact" />
        <div className="actions">
          {locked ? (
            <Button variant="secondary" disabled>
              Review settings
            </Button>
          ) : (
            <Popover label="Review settings" surfaceId="S-08">
              <h3>This learning session</h3>
              <SettingsSummary settings={local.bundle.settings} variant="compact" />
              <p>These settings are frozen. Changes apply to the next session.</p>
              <a className="button secondary" href={`/teacher/students/${studentId}`}>
                Edit before starting
              </a>
            </Popover>
          )}
        </div>
      </Panel>
    </div>
  );
}
