import { expect, test } from 'vitest';
import { schemaErrors } from './validation';
import { MockRepository } from './repository';
test('standalone validators validate CSRF and authentication through the repository', async () => {
  const repository = new MockRepository();
  expect(
    schemaErrors('Csrf', { token: repository.state.csrf, headerName: 'X-CSRF-TOKEN' }),
  ).toBeNull();
  const result = await repository.dispatch(
    'readCsrf',
    new Request('http://test/api/v1/auth/csrf'),
    {},
  );
  expect(result.body).toEqual({ token: repository.state.csrf, headerName: 'X-CSRF-TOKEN' });
});
