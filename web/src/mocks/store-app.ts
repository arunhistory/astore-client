import { http, HttpResponse } from 'msw';
import { appParam } from '../lib/store-app';
import { readState, save, token, id, sha256, dummyText, dummyFile, time } from './data';
import { guard, error } from './http';

export const storeAppHandlers = [
  http.post('/v1/app/handoff', async ({ request }) => {
    const denied = guard(request);
    if (denied) return denied;
    const state = await readState();
    if (!state.logged) return error(401, 'unauthenticated', 'ログインしてください');
    const body = (await request.json()) as { state: string; challenge: string };
    if (!appParam(body.state) || !appParam(body.challenge))
      return error(400, 'invalid_request', '入力を確認してください');
    return HttpResponse.json({
      redirect: 'astore://login?code=' + token() + '&state=' + body.state,
    });
  }),
  http.get(
    '/v1/store-app',
    async ({ request }) =>
      guard(request) ??
      HttpResponse.json({
        version_name: '1.0.0',
        version_code: 1,
        release_file_id: id(501),
        size_bytes: dummyFile.length,
        sha256: await sha256(dummyText),
        signer_sha256: '0'.repeat(64),
        min_os: 'Android 8.0',
      }),
  ),
  http.post('/v1/store-app/download', async ({ request }) => {
    const denied = guard(request);
    if (denied) return denied;
    const state = await readState();
    const now = Date.now();
    const recent = (state.storeDownloads ?? []).filter((at) => at > now - 3600000);
    if (recent.length >= 10)
      return error(429, 'rate_limited', '時間をおいて再試行してください', 3600);
    state.storeDownloads = [...recent, now];
    const key = token();
    state.downloads[key] = { expires: now + 600000, platform: 'android' };
    save(state);
    return HttpResponse.json({
      url: '/dl/' + key,
      expires_at: time(600000),
      sha256: await sha256(dummyText),
      size_bytes: dummyFile.length,
      filename: 'astore-mock.txt',
    });
  }),
];
