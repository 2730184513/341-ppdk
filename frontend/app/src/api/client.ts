import type { DTO, Envelope } from './types';
import { ApiResponseError } from './errors';
import { assertApiTransportReady } from './transport';
export type ActivityCatalog = DTO['ActivityCatalog'];
export class ApiError extends Error {
  constructor(
    public status: number,
    public problem: DTO['Problem'],
  ) {
    super(problem.detail);
    this.name = 'ApiError';
  }
}
const etags = new Map<string, string>();
let csrf: DTO['Csrf'] | undefined;
export async function refreshCsrf() {
  csrf = await request('Csrf', '/api/v1/auth/csrf');
  return csrf;
}

async function readDto<K extends keyof DTO>(schema: K, response: Response): Promise<DTO[K]> {
  const mediaType = response.headers.get('Content-Type')?.split(';')[0].trim().toLowerCase();
  const json = mediaType === 'application/json';
  if (!json && !(schema === 'Problem' && mediaType === 'application/problem+json'))
    throw new ApiResponseError(response.status, schema);
  try {
    const value: unknown = await response.json();
    // Validation is loaded on demand; it does not add schema parsing to the first paint.
    const { parseDto } = await import('./parse');
    return parseDto(schema, value);
  } catch {
    throw new ApiResponseError(response.status, schema);
  }
}

async function send(path: string, init: RequestInit = {}, retryCsrf = true): Promise<Response> {
  assertApiTransportReady();
  if (!navigator.onLine)
    throw new Error(
      'Offline. Teacher actions and confirmation need an online connection. Saved learning can continue on this device.',
    );
  const url = new URL(path, 'http://same-origin.invalid');
  if (
    !path.startsWith('/api/v1/') ||
    path.includes('\\') ||
    url.origin !== 'http://same-origin.invalid' ||
    !url.pathname.startsWith('/api/v1/') ||
    url.hash
  )
    throw new Error('Only same-origin API paths are allowed.');
  const mutation = init.method !== undefined && init.method.toUpperCase() !== 'GET';
  if (mutation && !csrf) await refreshCsrf();
  assertApiTransportReady();
  const headers = new Headers(init.headers);
  headers.set('Accept', 'application/json');
  if (init.body) headers.set('Content-Type', 'application/json');
  if (csrf && mutation) headers.set(csrf.headerName, csrf.token);
  const response = await fetch(path, { ...init, credentials: 'same-origin', headers });
  assertApiTransportReady();
  if (!response.ok) {
    const problem = await readDto('Problem', response);
    assertApiTransportReady();
    if (problem.status !== response.status) throw new ApiResponseError(response.status, 'Problem');
    if (mutation && response.status === 403 && problem.code === 'CSRF_INVALID' && retryCsrf) {
      await refreshCsrf();
      return send(path, init, false);
    }
    throw new ApiError(response.status, problem);
  }
  return response;
}

export async function request<K extends keyof DTO>(
  schema: K,
  path: string,
  init: RequestInit = {},
): Promise<DTO[K]> {
  const response = await send(path, init);
  const value = await readDto(schema, response);
  assertApiTransportReady();
  const etag = response.headers.get('ETag');
  if (etag) etags.set(path, etag);
  return value;
}
const id = encodeURIComponent;
const studentPath = (studentId: string) => '/api/v1/students/' + id(studentId);
const contextPath = (contextId: string) => '/api/v1/learning-contexts/' + id(contextId);
const attemptPath = (attemptId: string) => '/api/v1/attempts/' + id(attemptId);
function write<K extends keyof DTO>(
  schema: K,
  path: string,
  method: string,
  body?: unknown,
  versioned = false,
) {
  const etag = etags.get(path);
  return request(schema, path, {
    method,
    ...(body !== undefined ? { body: JSON.stringify(body) } : {}),
    ...(versioned && etag ? { headers: { 'If-Match': etag } } : {}),
  });
}
export function query(values: Record<string, string | number | boolean | undefined>) {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(values))
    if (value !== undefined && value !== '') params.set(key, String(value));
  return params.size ? '?' + params : '';
}
export const api = {
  csrf: refreshCsrf,
  session: () => request('SessionView', '/api/v1/auth/session'),
  login: async (body: DTO['LoginRequest']) => {
    const session = await write('SessionView', '/api/v1/auth/login', 'POST', body);
    csrf = undefined;
    etags.clear();
    return session;
  },
  logout: async () => {
    const response = await send('/api/v1/auth/logout', { method: 'POST' });
    if (response.status !== 204) throw new ApiResponseError(response.status);
    assertApiTransportReady();
    csrf = undefined;
    etags.clear();
  },
  students: (filters: { page?: number; pageSize?: number; includeArchived?: boolean } = {}) =>
    request('StudentPage', '/api/v1/students' + query(filters)),
  createStudent: (body: DTO['StudentCreate']) => write('Student', '/api/v1/students', 'POST', body),
  student: (studentId: string) => request('Student', studentPath(studentId)),
  updateStudent: (studentId: string, body: DTO['StudentPatch']) =>
    write('Student', studentPath(studentId), 'PATCH', body, true),
  activities: () => request('ActivityCatalog', '/api/v1/activities'),
  activity: (activityId: string, version: number) =>
    request('ActivityDefinition', `/api/v1/activities/${id(activityId)}/versions/${version}`),
  plan: (studentId: string) => request('Plan', studentPath(studentId) + '/plan'),
  replacePlan: (studentId: string, body: DTO['PlanWrite']) =>
    write('Plan', studentPath(studentId) + '/plan', 'PUT', body, true),
  prepare: (body: DTO['PrepareContextRequest']) =>
    write('ContextInfo', '/api/v1/learning-contexts', 'POST', body),
  context: (contextId: string) => request('ContextInfo', contextPath(contextId)),
  bundle: (contextId: string) => request('LearningBundle', contextPath(contextId) + '/bundle'),
  activate: async (contextId: string, bundleDigest: string) => {
    const receipt = await write('ActivationReceipt', contextPath(contextId) + '/activate', 'POST', {
      bundleDigest,
    });
    csrf = undefined;
    etags.clear();
    return receipt;
  },
  close: (contextId: string) => write('ContextInfo', contextPath(contextId) + '/close', 'POST'),
  teacherSession: async (contextId: string, body: DTO['LoginRequest']) => {
    const session = await write(
      'SessionView',
      contextPath(contextId) + '/teacher-session',
      'POST',
      body,
    );
    csrf = undefined;
    etags.clear();
    return session;
  },
  resumeContext: async (contextId: string) => {
    const session = await write('SessionView', contextPath(contextId) + '/resume', 'POST');
    csrf = undefined;
    etags.clear();
    return session;
  },
  putAttempt: (envelope: Envelope) =>
    write('AttemptReceipt', attemptPath(envelope.attemptId), 'PUT', envelope),
  attempt: (attemptId: string) => request('AttemptDetail', attemptPath(attemptId)),
  attempts: (studentId: string, filters: Record<string, string | number | undefined> = {}) =>
    request('AttemptPage', studentPath(studentId) + '/attempts' + query(filters)),
  summary: (studentId: string, filters: Record<string, string | number | undefined> = {}) =>
    request('Summary', studentPath(studentId) + '/summary' + query(filters)),
};
