import { ErrorDetails } from '../../components/ErrorDetails';
import { useState } from 'react';
import { api } from '../../api/client';
import { useQuery } from '../../api/useQuery';
import { Button } from '../../components/Button';
import { StudentWorkspaceNav } from '../../components/StudentWorkspaceNav';
import { Dialog, Identity, Notice } from '../../components/ui';
import { ProfileActions, ProfilePanels } from './ProfilePresentation';
import { StudentEditor } from './StudentEditor';
import { allLocal, type LocalContext } from '../../storage/database';
export function StudentProfile({ studentId }: { studentId: string }) {
  const result = useQuery('student:' + studentId, async () => {
    const [student, plan, catalog] = await Promise.all([
      api.student(studentId),
      api.plan(studentId),
      api.activities(),
    ]);
    return { student, plan, catalog };
  });
  const [editing, setEditing] = useState(false);
  const [archiving, setArchiving] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const student = result.data?.student;
  const known = useQuery('profile-known:' + studentId, async () => {
    const session = await api.session();
    if (session.mode !== 'TEACHER') throw new Error('Teacher identity is unavailable.');
    return (await allLocal<LocalContext>('context:')).filter(
      (context) =>
        context.info.studentId === studentId &&
        context.info.ownerTeacherId === session.teacherId &&
        context.info.status === 'ACTIVE',
    );
  });
  async function archive() {
    if (busy) return;
    setBusy(true);
    setError('');
    try {
      await api.updateStudent(studentId, { archived: true });
      setArchiving(false);
      result.reload();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unable to archive.');
    } finally {
      setBusy(false);
    }
  }
  return (
    <>
      <div className="breadcrumb">
        <a href="/teacher/students">Students</a>
        <span>›</span>
        <span>Profile</span>
      </div>
      {result.loading && <p role="status">Loading profile…</p>}
      {result.error && (
        <Notice
          tone="danger"
          title="Profile unavailable"
          action={<Button onClick={result.reload}>Retry</Button>}
        >
          <ErrorDetails error={result.error} />
        </Notice>
      )}
      {student && result.data && (
        <>
          <Identity
            title={student.alias}
            alias={student.alias}
            avatarKey={student.avatarKey}
            subtitle="Overview"
          />
          <StudentWorkspaceNav studentId={studentId} active="Overview" />
          {student.archived && (
            <Notice title="Archived profile" tone="neutral">
              History is retained. An existing learning arrangement is not automatically closed.
            </Notice>
          )}
          {known.error && (
            <Notice title="Known handovers unavailable" tone="warning">
              Local handovers could not be checked on this browser.
            </Notice>
          )}
          {known.data?.some(
            (context) => context.info.ownerTeacherId === student.ownerTeacherId,
          ) && (
            <Notice title="Active handover known on this browser" tone="info">
              <p>The original frozen activities and settings remain available on this device.</p>
              <div className="actions">
                {!student.archived && (
                  <a className="button secondary" href={`/teacher/students/${studentId}/handoff`}>
                    Resume original handover
                  </a>
                )}
                <a className="button secondary" href="/teacher/sync">
                  Review known handovers
                </a>
              </div>
            </Notice>
          )}
          <ProfilePanels
            student={student}
            studentId={studentId}
            data={result.data}
            onEdit={() => setEditing(true)}
          />
          <ProfileActions
            student={student}
            studentId={studentId}
            data={result.data}
            onArchive={() => setArchiving(true)}
          />
          {editing && (
            <StudentEditor
              student={student}
              onClose={() => setEditing(false)}
              onSaved={() => {
                setEditing(false);
                result.reload();
              }}
            />
          )}
          {archiving && (
            <Dialog
              title="Archive this student?"
              surfaceId="S-04"
              onClose={() => setArchiving(false)}
              busy={busy}
            >
              <p>
                <strong>{student.alias}</strong> will become read only. This cannot be undone.
                History and saved records are kept; an active handover is not closed.
              </p>
              {error && (
                <Notice tone="danger" title="Not archived">
                  {error}
                </Notice>
              )}
              <div className="actions">
                <Button
                  data-safe
                  variant="secondary"
                  onClick={() => setArchiving(false)}
                  disabled={busy}
                >
                  Keep student
                </Button>
                <Button variant="danger" onClick={() => void archive()} pending={busy}>
                  Archive student
                </Button>
              </div>
            </Dialog>
          )}
        </>
      )}
    </>
  );
}
