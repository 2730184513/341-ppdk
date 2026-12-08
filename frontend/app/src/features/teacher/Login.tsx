import { isMock } from '../../config/runtime';
import { PageFrame } from '../../components/PageFrame';
import { useRef, useState } from 'react';
import { api, ApiError } from '../../api/client';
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
      setError(
        e instanceof ApiError && e.status === 401
          ? 'Username or password is incorrect. Your username is kept; re-enter your password.'
          : 'Sign in could not be confirmed. Check your connection, then try again.',
      );
      if (e instanceof ApiError && e.status === 401) {
        setPassword('');
        passwordInput.current?.focus();
      }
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
                <Notice title="Unable to sign in" tone="danger">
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
              Mock prototype. Username <strong>teacher</strong> opens the sample student. Use a
              virtual password. Other usernames have empty spaces. No real credentials.
            </p>
          )}
        </Panel>
      </div>
    </PageFrame>
  );
}
