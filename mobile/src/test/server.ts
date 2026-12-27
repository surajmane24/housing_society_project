/** A fake server for the screen tests: `routes['POST /api/v1/auth/otp']`. Unknown calls answer 404. */
type Handler = (request: Request) => Response | Promise<Response>;

export const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });
export const problem = (status: number, code: string, extra: Record<string, unknown> = {}) =>
  json({ status, code, title: code, type: 'urn:test', ...extra }, status);

export const ME = {
  memberId: '00000000-0000-4000-8000-000000000001',
  personId: '00000000-0000-4000-8000-000000000002',
  name: 'Asha Patil',
  mobile: '+919000000101',
  email: 'asha@example.com',
  language: 'en',
  society: { id: '00000000-0000-4000-8000-000000000003', name: 'Green Meadows Society' },
  flatLabels: [] as string[],
  roles: ['SOCIETY_ADMIN'],
  permissions: ['PROFILE_OWN', 'SESSION_OWN', 'PEOPLE_VIEW'],
  status: 'ACTIVE',
  emailConfirmed: false,
  webAppUrl: 'http://localhost:3000',
  version: 3,
};
export const tokens = {
  accessToken: 'access-1',
  expiresInSeconds: 600,
  personId: ME.personId,
  refreshToken: 'refresh-1',
};

export function fakeServer(routes: Record<string, Handler>) {
  const calls: { key: string; body: unknown; headers: Headers }[] = [];
  const fetch = jest.fn(async (input: Request) => {
    const key = `${input.method} ${new URL(input.url).pathname}`;
    const text = await input.clone().text();
    calls.push({
      key,
      body: text && !input.headers.get('content-type')?.startsWith('multipart') ? JSON.parse(text) : undefined,
      headers: input.headers,
    });
    const handler = routes[key];
    return handler ? handler(input) : problem(404, 'NOT_FOUND');
  });
  return {
    fetch: fetch as unknown as typeof globalThis.fetch,
    calls,
    count: (key: string) => calls.filter((c) => c.key === key).length,
  };
}
