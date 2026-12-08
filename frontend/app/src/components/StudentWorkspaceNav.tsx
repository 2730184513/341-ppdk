export function StudentWorkspaceNav({
  studentId,
  active,
}: {
  studentId: string;
  active: 'Overview' | 'Activities' | 'Progress';
}) {
  const base = '/teacher/students/' + encodeURIComponent(studentId);
  return (
    <nav className="student-workspace-nav" aria-label="Student workspace">
      {(['Overview', 'Activities', 'Progress'] as const).map((label) => (
        <a
          key={label}
          href={base + { Overview: '', Activities: '/plan', Progress: '/progress' }[label]}
          aria-current={label === active ? 'page' : undefined}
        >
          {label}
        </a>
      ))}
    </nav>
  );
}
