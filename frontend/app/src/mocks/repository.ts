import content from './activities.json';
import fixtures from './seed.generated.json';
import type { Activity, Bundle, DTO, Session, Student } from '../api/types';
import { schemaErrors } from './validation';
import { replayAttempt } from '../features/learning/evidence';
import { canonical } from './canonical';
import { confirmedSet, listItem, summarize } from './reporting';

const NAMESPACE = 'ppdk.mock-server.v1';
const EXPIRES = '2099-01-01T00:00:00Z';
const SEED_TEACHER = fixtures.readStudent.ownerTeacherId;
const activities = content.activities as Activity[];
const responses: Record<string, string> = {
  readCsrf: 'Csrf',
  readSession: 'SessionView',
  login: 'SessionView',
  listStudents: 'StudentPage',
  createStudent: 'Student',
  readStudent: 'Student',
  updateStudent: 'Student',
  listActivities: 'ActivityCatalog',
  readActivity: 'ActivityDefinition',
  readPlan: 'Plan',
  replacePlan: 'Plan',
  prepareContext: 'ContextInfo',
  readContext: 'ContextInfo',
  readBundle: 'LearningBundle',
  activateContext: 'ActivationReceipt',
  closeContext: 'ContextInfo',
  createContextTeacherSession: 'SessionView',
  resumeContext: 'SessionView',
  putAttempt: 'AttemptReceipt',
  readAttempt: 'AttemptDetail',
  listAttempts: 'AttemptPage',
  readSummary: 'Summary',
};
type Frozen = {
  info: DTO['ContextInfo'];
  bundle: Bundle;
  deviceId: string;
  prepareInput: DTO['PrepareContextRequest'];
};
export type RepositoryState = {
  session: Session;
  csrf: string;
  teachers: Record<string, string>;
  students: Record<string, Student>;
  plans: Record<string, DTO['Plan']>;
  contexts: Record<string, Frozen>;
  attempts: Record<string, DTO['AttemptDetail']>;
};
export class MockProblem extends Error {
  constructor(
    public status: number,
    public code: string,
    detail: string,
  ) {
    super(detail);
  }
}
export function reject(status: number, code: string, detail: string): never {
  throw new MockProblem(status, code, detail);
}
export function assertSchema(name: string, body: unknown) {
  const errors = schemaErrors(name, body);
  if (errors) reject(422, 'VALIDATION_FAILED', errors);
}
function seed(): RepositoryState {
  return {
    session: { mode: 'ANONYMOUS' },
    csrf: crypto.randomUUID(),
    teachers: { teacher: SEED_TEACHER },
    students: { [fixtures.readStudent.id]: structuredClone(fixtures.readStudent) as Student },
    plans: { [fixtures.readStudent.id]: structuredClone(fixtures.readPlan) as DTO['Plan'] },
    contexts: {},
    attempts: {},
  };
}
export type MockResult = { body: unknown; status?: number; version?: number };
export class MockRepository {
  state = seed();
  constructor(private persistent = false) {
    this.reload();
  }
  reload() {
    if (!this.persistent) return;
    const saved = localStorage.getItem(NAMESPACE);
    if (saved) this.state = JSON.parse(saved) as RepositoryState;
  }
  persist() {
    if (this.persistent) localStorage.setItem(NAMESPACE, JSON.stringify(this.state));
  }
  teacher() {
    if (this.state.session.mode !== 'TEACHER')
      reject(
        this.state.session.mode === 'ANONYMOUS' ? 401 : 403,
        'ROLE_FORBIDDEN',
        'Sign in to the teacher area.',
      );
    return this.state.session.teacherId;
  }
  student(id: string) {
    const teacherId = this.teacher();
    const student = this.state.students[id];
    if (!student || student.ownerTeacherId !== teacherId)
      reject(404, 'RESOURCE_NOT_FOUND', 'Student is unavailable for this teacher.');
    return student;
  }
  plan(id: string): DTO['Plan'] {
    this.student(id);
    return (
      this.state.plans[id] ?? {
        studentId: id,
        planId: null,
        revisionId: null,
        version: 0,
        entries: [],
      }
    );
  }
  context(id: string) {
    const frozen = this.state.contexts[id];
    const session = this.state.session;
    if (session.mode === 'ANONYMOUS') reject(401, 'AUTH_REQUIRED', 'Sign in to continue.');
    const allowed =
      session.mode === 'TEACHER'
        ? frozen?.info.ownerTeacherId === session.teacherId
        : session.contextId === id;
    if (!frozen || !allowed)
      reject(404, 'RESOURCE_NOT_FOUND', 'Learning arrangement is unavailable.');
    return frozen;
  }
  match(headers: Headers, version: number) {
    const etag = headers.get('If-Match');
    if (!etag)
      reject(
        428,
        'PRECONDITION_REQUIRED',
        'Reload the current version before saving. Your changes are kept.',
      );
    if (etag !== `"${version}"`)
      reject(
        412,
        'VERSION_MISMATCH',
        'This record changed. Your changes are kept; reload and review the current version.',
      );
  }
  async dispatch(
    operation: string,
    request: Request,
    params: Record<string, string>,
  ): Promise<MockResult> {
    this.reload();
    const body = request.method === 'GET' ? undefined : await request.json().catch(() => undefined);
    if (request.method !== 'GET' && request.headers.get('X-CSRF-TOKEN') !== this.state.csrf)
      reject(403, 'CSRF_INVALID', 'Refresh the session and try again.');
    const result = await this.execute(operation, request, params, body);
    if (responses[operation]) {
      const errors = schemaErrors(responses[operation], result.body);
      if (errors) throw new Error(`Mock ${operation} response violates contract: ${errors}`);
    }
    this.persist();
    return structuredClone(result);
  }
  async execute(
    operation: string,
    request: Request,
    p: Record<string, string>,
    body: unknown,
  ): Promise<MockResult> {
    const url = new URL(request.url);
    if (operation === 'readCsrf')
      return { body: { token: this.state.csrf, headerName: 'X-CSRF-TOKEN' } };
    if (operation === 'readSession') return { body: this.state.session };
    if (operation === 'login') {
      if (this.state.session.mode === 'LEARNER')
        reject(403, 'ROLE_FORBIDDEN', 'Ask the original teacher through this learning session.');
      assertSchema('LoginRequest', body);
      const login = body as DTO['LoginRequest'];
      if (!login.username.trim() || !login.password.trim())
        reject(401, 'INVALID_CREDENTIALS', 'Enter a virtual username and password.');
      const name = login.username.trim().toLowerCase();
      this.state.teachers[name] ??= crypto.randomUUID();
      this.state.session = {
        mode: 'TEACHER',
        teacherId: this.state.teachers[name],
        expiresAt: EXPIRES,
      };
      this.state.csrf = crypto.randomUUID();
      return { body: this.state.session };
    }
    if (operation === 'logout') {
      this.state.session = { mode: 'ANONYMOUS' };
      this.state.csrf = crypto.randomUUID();
      return { body: null, status: 204 };
    }
    if (operation === 'listStudents') {
      const owner = this.teacher();
      const students = Object.values(this.state.students).filter(
        (s) =>
          s.ownerTeacherId === owner &&
          (url.searchParams.get('includeArchived') === 'true' || !s.archived),
      );
      return { body: paginate(students, url) };
    }
    if (operation === 'createStudent') {
      const ownerTeacherId = this.teacher();
      assertSchema('StudentCreate', body);
      const candidate = body as DTO['StudentCreate'];
      if (!candidate.alias.trim()) reject(422, 'VALIDATION_FAILED', 'Alias cannot be blank.');
      const student: Student = {
        ...candidate,
        id: crypto.randomUUID(),
        ownerTeacherId,
        version: 1,
        archived: false,
      };
      this.state.students[student.id] = student;
      return { body: student, status: 201, version: 1 };
    }
    if (operation === 'readStudent') {
      const student = this.student(p.studentId);
      return { body: student, version: student.version };
    }
    if (operation === 'updateStudent') {
      const student = this.student(p.studentId);
      this.match(request.headers, student.version);
      assertSchema('StudentPatch', body);
      const candidate = body as DTO['StudentPatch'];
      if (candidate.alias !== undefined && !candidate.alias.trim())
        reject(422, 'VALIDATION_FAILED', 'Alias cannot be blank.');
      const nextAlias = candidate.alias !== undefined ? candidate.alias.trim() : student.alias;
      const nextAvatarKey = candidate.avatarKey ?? student.avatarKey;
      const nextSettings = candidate.settings ?? student.settings;
      const nextArchived = candidate.archived ?? student.archived;
      const changed =
        nextAlias !== student.alias ||
        nextAvatarKey !== student.avatarKey ||
        canonical(nextSettings) !== canonical(student.settings) ||
        nextArchived !== student.archived;
      if (student.archived) {
        if (!changed && candidate.archived === true)
          return { body: student, version: student.version };
        reject(409, 'STUDENT_ARCHIVED', 'Archived profiles are read only. History is retained.');
      }
      if (!changed) return { body: student, version: student.version };
      const updated: Student = {
        ...student,
        alias: nextAlias,
        avatarKey: nextAvatarKey,
        settings: structuredClone(nextSettings),
        archived: nextArchived,
        version: student.version + 1,
      };
      this.state.students[student.id] = updated;
      return { body: updated, version: updated.version };
    }
    if (operation === 'listActivities') {
      this.teacher();
      return {
        body: {
          items: activities.map(({ items: _items, resources: _resources, ...summary }) => summary),
        },
      };
    }
    if (operation === 'readActivity') {
      this.teacher();
      const activity = activities.find(
        (a) => a.id === p.activityId && a.version === Number(p.version),
      );
      if (!activity) reject(404, 'ACTIVITY_NOT_FOUND', 'Activity version is unavailable.');
      return { body: activity };
    }
    if (operation === 'readPlan') {
      const plan = this.plan(p.studentId);
      return { body: plan, version: plan.version };
    }
    if (operation === 'replacePlan') return this.replacePlan(p.studentId, request.headers, body);
    if (operation === 'prepareContext') return this.prepare(body);
    if (operation === 'readContext') return { body: this.context(p.contextId).info };
    if (operation === 'readBundle') return { body: this.context(p.contextId).bundle };
    if (operation === 'activateContext') return this.activate(p.contextId, body);
    if (operation === 'createContextTeacherSession')
      return this.verifyContextTeacher(p.contextId, body);
    if (operation === 'resumeContext') return this.resumeContext(p.contextId);
    if (operation === 'closeContext') {
      this.teacher();
      const context = this.context(p.contextId);
      context.info.status = 'CLOSED';
      context.info.closedAt ??= new Date().toISOString();
      return { body: context.info };
    }
    if (operation === 'putAttempt') return this.putAttempt(p.attemptId, body);
    if (operation === 'readAttempt') {
      const detail = this.state.attempts[p.attemptId];
      this.teacher();
      if (!detail) reject(404, 'RESOURCE_NOT_FOUND', 'Attempt is unavailable.');
      this.student(detail.receipt.studentId);
      return { body: { ...detail, context: this.state.contexts[detail.receipt.contextId].info } };
    }
    if (operation === 'listAttempts' || operation === 'readSummary') {
      this.student(p.studentId);
      const attempts = confirmedSet(Object.values(this.state.attempts), p.studentId, url);
      return {
        body:
          operation === 'readSummary'
            ? summarize(attempts, p.studentId, url)
            : paginate(attempts.map(listItem), url),
      };
    }
    reject(503, 'SERVICE_UNAVAILABLE', 'This Mock operation is not implemented yet.');
  }
  verifyContextTeacher(contextId: string, body: unknown): MockResult {
    assertSchema('LoginRequest', body);
    const session = this.state.session;
    if (session.mode === 'ANONYMOUS') reject(401, 'AUTH_REQUIRED', 'Sign in to continue.');
    if (session.mode !== 'LEARNER')
      reject(403, 'ROLE_FORBIDDEN', 'Use the current learning session.');
    const context = this.context(contextId);
    if (context.info.status === 'CLOSED')
      reject(403, 'CONTEXT_CLOSED', 'This session is no longer active.');
    if (context.info.status !== 'ACTIVE')
      reject(403, 'CONTEXT_NOT_ACTIVATED', 'This session has not started.');
    const input = body as DTO['LoginRequest'];
    const username = input.username.trim().toLowerCase();
    const password = input.password.trim();
    if (!username || !password || this.state.teachers[username] !== context.info.ownerTeacherId)
      reject(401, 'INVALID_CREDENTIALS', 'Username or password is incorrect.');
    this.state.session = {
      mode: 'TEACHER',
      teacherId: context.info.ownerTeacherId,
      expiresAt: EXPIRES,
    };
    this.state.csrf = crypto.randomUUID();
    return { body: this.state.session };
  }
  resumeContext(contextId: string): MockResult {
    this.teacher();
    const context = this.context(contextId);
    if (context.info.status === 'CLOSED') reject(409, 'CONTEXT_CLOSED', 'This session has closed.');
    if (context.info.status !== 'ACTIVE')
      reject(403, 'CONTEXT_NOT_ACTIVATED', 'This session has not started.');
    if (this.state.students[context.info.studentId]?.archived)
      reject(409, 'STUDENT_ARCHIVED', 'Archived students cannot resume. End this session instead.');
    this.state.session = {
      mode: 'LEARNER',
      contextId,
      expiresAt: EXPIRES,
    };
    this.state.csrf = crypto.randomUUID();
    return { body: this.state.session };
  }
  putAttempt(id: string, body: unknown): MockResult {
    assertSchema('AttemptEnvelope', body);
    const candidate = body as DTO['AttemptEnvelope'];
    if (id.toLowerCase() !== candidate.attemptId.toLowerCase())
      reject(422, 'ID_MISMATCH', 'Path and evidence ID must match.');
    const prior = this.state.attempts[id.toLowerCase()];
    const context = this.context(prior?.receipt.contextId ?? candidate.contextId);
    if (!context.info.activatedAt)
      reject(
        403,
        'CONTEXT_NOT_ACTIVATED',
        'Only previously activated arrangements can submit records.',
      );
    if (this.state.session.mode === 'LEARNER' && context.info.status !== 'ACTIVE')
      reject(403, 'CONTEXT_CLOSED', 'Ask the original teacher to sync the saved record.');
    if (prior) {
      if (canonical(prior.evidence) !== canonical(candidate))
        reject(
          409,
          'ATTEMPT_CONFLICT',
          'This ID already has different evidence. The original record is kept.',
        );
      return { body: { ...prior.receipt, replayed: true } };
    }
    if (candidate.deviceId !== context.deviceId)
      reject(422, 'EVIDENCE_CONTEXT_MISMATCH', 'Evidence must belong to the original device.');
    const activity = context.bundle.activities.find(
      (a) => a.id === candidate.activityId && a.version === candidate.activityVersion,
    );
    if (!activity)
      reject(
        422,
        'EVIDENCE_CONTEXT_MISMATCH',
        'Activity version must belong to the frozen arrangement.',
      );
    let derived: ReturnType<typeof replayAttempt>;
    try {
      derived = replayAttempt(activity, candidate, context.bundle.settings);
    } catch (error) {
      reject(422, 'INVALID_EVIDENCE', error instanceof Error ? error.message : 'Invalid evidence.');
    }
    const receipt: DTO['AttemptReceipt'] = {
      attemptId: candidate.attemptId,
      contextId: context.info.contextId,
      studentId: context.info.studentId,
      state: derived.state,
      receivedAt: new Date().toISOString(),
      counts: derived.counts,
      rewardKind: derived.rewardKind,
      replayed: false,
    };
    const detail: DTO['AttemptDetail'] = {
      receipt,
      activityId: activity.id,
      activityVersion: activity.version,
      settings: context.bundle.settings,
      deviceId: candidate.deviceId,
      occurredAt: candidate.endedAt,
      activeMs: candidate.activeMs,
      items: derived.items,
      adultAssistance: 'UNKNOWN',
      context: context.info,
      bundle: context.bundle,
      evidence: candidate,
    };
    this.state.attempts[id.toLowerCase()] = structuredClone(detail);
    return { body: receipt, status: 201 };
  }
  replacePlan(id: string, headers: Headers, body: unknown): MockResult {
    const student = this.student(id);
    const current = this.plan(id);
    this.match(headers, current.version);
    assertSchema('PlanWrite', body);
    const candidate = body as DTO['PlanWrite'];
    if (student.archived) reject(409, 'STUDENT_ARCHIVED', 'Archived profiles are read only.');
    if (new Set(candidate.entries.map((e) => e.activityId)).size !== candidate.entries.length)
      reject(422, 'VALIDATION_FAILED', 'Each activity can be added once.');
    if (
      candidate.entries.some(
        (e) => !activities.some((a) => a.id === e.activityId && a.version === e.activityVersion),
      )
    )
      reject(404, 'ACTIVITY_NOT_FOUND', 'Select an available activity version.');
    const updated = {
      ...current,
      planId: current.planId ?? crypto.randomUUID(),
      revisionId: crypto.randomUUID(),
      version: current.version + 1,
      entries: candidate.entries,
    };
    this.state.plans[id] = updated;
    return { body: updated, version: updated.version };
  }
  async prepare(body: unknown): Promise<MockResult> {
    this.teacher();
    assertSchema('PrepareContextRequest', body);
    const candidate = body as DTO['PrepareContextRequest'];
    const existing = this.state.contexts[candidate.contextId];
    if (existing) {
      this.context(candidate.contextId);
      if (canonical(existing.prepareInput) !== canonical(candidate))
        reject(
          409,
          'CONTEXT_ID_CONFLICT',
          'This preparation ID cannot be reused for different data.',
        );
      return { body: existing.info };
    }
    const student = this.student(candidate.studentId);
    const plan = this.plan(student.id);
    if (student.archived)
      reject(
        409,
        'STUDENT_ARCHIVED',
        'Archived profiles are read only and cannot prepare a new learning session.',
      );
    if (
      student.version !== candidate.expectedProfileVersion ||
      plan.revisionId !== candidate.planRevisionId
    )
      reject(
        409,
        'CONTEXT_STALE',
        'The saved profile or plan changed. Review them before preparing again.',
      );
    if (!plan.revisionId || !plan.entries.length)
      reject(409, 'CONTEXT_STALE', 'Save an arrangement first.');
    const bundle: Bundle = {
      contextId: candidate.contextId,
      bundleVersion: 1,
      bundleDigest: '0'.repeat(64),
      student: {
        id: student.id,
        alias: student.alias,
        avatarKey: student.avatarKey,
        ownerTeacherId: student.ownerTeacherId,
      },
      settings: structuredClone(student.settings),
      planRevisionId: plan.revisionId,
      activities: plan.entries.map((e) =>
        structuredClone(
          activities.find((a) => a.id === e.activityId && a.version === e.activityVersion)!,
        ),
      ),
    };
    const { bundleDigest: _digest, ...digestInput } = bundle;
    const bytes = new TextEncoder().encode(canonical(digestInput));
    bundle.bundleDigest = Array.from(
      new Uint8Array(await crypto.subtle.digest('SHA-256', bytes)),
      (b) => b.toString(16).padStart(2, '0'),
    ).join('');
    const info: DTO['ContextInfo'] = {
      contextId: candidate.contextId,
      ownerTeacherId: student.ownerTeacherId,
      studentId: student.id,
      planRevisionId: plan.revisionId,
      profileVersion: student.version,
      status: 'PREPARED',
      bundleDigest: bundle.bundleDigest,
      createdAt: new Date().toISOString(),
      activatedAt: null,
      closedAt: null,
    };
    this.state.contexts[candidate.contextId] = {
      info,
      bundle,
      deviceId: candidate.deviceId,
      prepareInput: structuredClone(candidate),
    };
    return { body: info, status: 201 };
  }
  activate(id: string, body: unknown): MockResult {
    assertSchema('ActivateRequest', body);
    const context = this.context(id);
    if (context.info.status === 'CLOSED')
      reject(409, 'CONTEXT_CLOSED', 'This learning arrangement has ended.');
    if ((body as DTO['ActivateRequest']).bundleDigest !== context.info.bundleDigest)
      reject(409, 'BUNDLE_MISMATCH', 'Prepare the matching resources again.');
    const replayed = context.info.status === 'ACTIVE';
    const wasLearner = this.state.session.mode === 'LEARNER';
    if (
      replayed &&
      this.state.session.mode === 'TEACHER' &&
      this.student(context.info.studentId).archived
    )
      reject(409, 'STUDENT_ARCHIVED', 'Archived students cannot start a new teacher recovery.');
    if (!replayed) {
      this.teacher();
      const student = this.student(context.info.studentId);
      if (student.archived)
        reject(
          409,
          'STUDENT_ARCHIVED',
          'Archived profiles are read only and cannot start a new learning session.',
        );
      if (
        student.version !== context.info.profileVersion ||
        this.plan(student.id).revisionId !== context.info.planRevisionId
      )
        reject(409, 'CONTEXT_STALE', 'Profile or arrangement changed. Prepare a new session.');
      if (
        Object.values(this.state.contexts).some(
          (c) => c !== context && c.info.studentId === student.id && c.info.status === 'ACTIVE',
        )
      )
        reject(409, 'ACTIVE_CONTEXT_EXISTS', 'Use the already active arrangement.');
    }
    context.info.status = 'ACTIVE';
    context.info.activatedAt ??= new Date().toISOString();
    this.state.session = { mode: 'LEARNER', contextId: id, expiresAt: EXPIRES };
    if (!(replayed && wasLearner)) this.state.csrf = crypto.randomUUID();
    return {
      body: { contextId: id, mode: 'LEARNER', activatedAt: context.info.activatedAt, replayed },
    };
  }
}
export function paginate<T>(items: T[], url: URL) {
  const page = Number(url.searchParams.get('page') ?? 0);
  const pageSize = Number(url.searchParams.get('pageSize') ?? 20);
  if (
    !Number.isInteger(page) ||
    page < 0 ||
    !Number.isInteger(pageSize) ||
    pageSize < 1 ||
    pageSize > 50
  )
    reject(422, 'VALIDATION_FAILED', 'Use a valid page and page size (maximum 50).');
  return {
    items: items.slice(page * pageSize, (page + 1) * pageSize),
    page,
    pageSize,
    total: items.length,
  };
}
