import type { DTO, Student } from '../../api/types';
import { Button } from '../../components/Button';
import { ActivityRow, Notice, Panel, SettingsSummary } from '../../components/ui';

type ProfileData = { plan: DTO['Plan']; catalog: DTO['ActivityCatalog'] };
/** Current data is arranged in teaching order: activities, supports, then progress. */
export function ProfilePanels({
  student,
  studentId,
  data,
  onEdit,
}: {
  student: Student;
  studentId: string;
  data: ProfileData;
  onEdit: () => void;
}) {
  return (
    <div className="stack profile-panels">
      <Panel
        title="Next session activities"
        action={
          !student.archived && (
            <a className="button secondary" href={`/teacher/students/${studentId}/plan`}>
              Edit activities
            </a>
          )
        }
      >
        <p className="muted">
          {data.plan.entries.length} {data.plan.entries.length === 1 ? 'activity' : 'activities'}{' '}
          arranged for the next learning session
        </p>
        {data.plan.entries.map((entry, index) => {
          const activity = data.catalog.items.find(
            (a) => a.id === entry.activityId && a.version === entry.activityVersion,
          );
          return activity ? (
            <ActivityRow activity={activity} key={activity.id} index={index} />
          ) : (
            <Notice key={entry.activityId} title="Activity version unavailable" tone="warning">
              {entry.activityId} · Version {entry.activityVersion}
            </Notice>
          );
        })}
        {!data.plan.entries.length && (
          <div className="empty">
            <h3>Choose activities to begin</h3>
            <p>Choose 1–3 activities in the order you would like to offer them.</p>
          </div>
        )}
        {!student.archived && (
          <div className="actions">
            <a
              className="button primary"
              href={`/teacher/students/${studentId}/${data.plan.entries.length ? 'handoff' : 'plan'}`}
            >
              {data.plan.entries.length ? 'Prepare learning' : 'Choose activities'}
            </a>
          </div>
        )}
      </Panel>
      <Panel
        title="Learning supports"
        action={
          !student.archived && (
            <Button variant="secondary" onClick={onEdit}>
              Edit profile
            </Button>
          )
        }
      >
        <SettingsSummary
          settings={student.settings}
          basis="Defaults for the next learning session"
        />
        <p className="muted">
          A current learning session keeps its frozen activities and settings.
        </p>
      </Panel>
      <Panel title="Progress">
        <p>View confirmed practice records for this student.</p>
        <div className="actions">
          <a className="button secondary" href={`/teacher/students/${studentId}/progress`}>
            View progress
          </a>
        </div>
      </Panel>
    </div>
  );
}
export function ProfileActions({
  student,
  onArchive,
}: {
  student: Student;
  studentId: string;
  data: ProfileData;
  onArchive: () => void;
}) {
  if (student.archived) return null;
  return (
    <section className="profile-danger-zone section-gap" aria-label="Archive student">
      <h2>Archive student</h2>
      <p>
        Retain this student's history and stop new arrangements. An existing learning session is not
        closed.
      </p>
      <Button variant="danger" onClick={onArchive}>
        Archive student
      </Button>
    </section>
  );
}
