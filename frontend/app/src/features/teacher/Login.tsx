import { isMock } from '../../config/runtime';
import { PageFrame } from '../../components/PageFrame';
import { useRef, useState } from 'react';
import { api, ApiError, formatRetryWait } from '../../api/client';
import type { SessionSink } from '../../api/types';
import { navigate } from '../../routes/navigation';
import { Button } from '../../components/Button';
import { Icon } from '../../components/Icon';
import { Notice, Panel } from '../../components/ui';
export function Login({
  onSession,
  initializing = false,
}: {
  onSession: SessionSink;
  initializing?: boolean;
}) {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [visible, setVisible] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const passwordInput = useRef<HTMLInputElement>(null);
  async function login() {
    if (busy || initializing) return;
    setBusy(true);
    setError('');
    try {
      const session = await api.login({ username, password });
      setPassword('');
      await onSession(session);
      const returnTo = new URLSearchParams(location.search).get('returnTo');
      navigate(returnTo === '/teacher/sync' ? returnTo : '/teacher/students', true);
    } catch (e) {
      let message = 'Sign in could not be confirmed. Check your connection, then try again.';
      if (e instanceof ApiError && e.status === 401) {
        message =
          'Username or password is incorrect. Your username is kept; re-enter your password.';
        setPassword('');
        passwordInput.current?.focus();
      } else if (e instanceof ApiError && e.status === 429) {
        message = `Too many sign-in attempts. Wait ${formatRetryWait(e.retryAfterMs)} before trying again.`;
      } else if (e instanceof ApiError && e.status < 500) {
        message =
          e.problem.detail || 'Sign in was not accepted. Review your details and try again.';
      }
      setError(message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <PageFrame className="login-page">
      <div className="login-layout">
        <div className="login-intro">
          <a className="brand" href="/login">
            PPDK Learning
          </a>
        </div>
        <Panel className="login-form">
          <h1>Teacher sign in</h1>
          <p className="muted">Manage students and prepare learning sessions.</p>
          {initializing && <p role="status">Checking your current session…</p>}
          <form
            onSubmit={(e) => {
              e.preventDefault();
              void login();
            }}
          >
            <div className="field">
              <label htmlFor="username">Username</label>
              <div className="input-with-icon">
                <span className="input-icon" aria-hidden="true">
                  <Icon name="student" size={24} />
                </span>
                <input
                  id="username"
                  disabled={initializing}
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  autoComplete="username"
                  aria-required="true"
                  aria-invalid={Boolean(error)}
                  aria-describedby={error ? 'login-error' : undefined}
                  required
                />
              </div>
            </div>
            <div className="field">
              <label htmlFor="password">Password</label>
              <div className="input-with-icon">
                <span className="input-icon" aria-hidden="true">
                  <Icon name="lock" size={24} />
                </span>
                <input
                  id="password"
                  ref={passwordInput}
                  disabled={initializing}
                  type={visible ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  autoComplete="current-password"
                  aria-required="true"
                  aria-invalid={Boolean(error)}
                  aria-describedby={error ? 'login-error' : undefined}
                  required
                />
              </div>
            </div>
            <label className="check-label">
              <input
                type="checkbox"
                checked={visible}
                onChange={(e) => setVisible(e.target.checked)}
              />
              Show password
            </label>
            <div className="login-status" aria-live="polite">
              {error && (
                <Notice id="login-error" title="Unable to sign in" tone="danger">
                  {error}
                </Notice>
              )}
            </div>
            <div className="actions">
              <Button type="submit" pending={busy} disabled={initializing}>
                {busy ? 'Signing in…' : 'Sign in'}
              </Button>
            </div>
          </form>
          {isMock && (
            <p className="login-footnote">
              Mock: <strong>teacher</strong> opens sample students. Other usernames start empty. Use
              a virtual password.
            </p>
          )}
        </Panel>
      </div>
    </PageFrame>
  );
}
