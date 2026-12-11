import { HttpResponse } from 'msw';
import { endpoint, conflict, missing } from './http';
import { githubFixture } from './github-fixture';
import type { State } from './data';
function status(state: State) {
  state.github ??= githubFixture(sessionStorage.getItem('astore-github-fixture') ?? 'unconfigured');
  return state.github;
}
export const githubHandlers = [
  endpoint('get', '/github', (state) => HttpResponse.json(status(state))),
  endpoint(
    'post',
    '/github/manifest',
    (state) => {
      if (status(state).app) return conflict();
      // 模擬画面では実際のGitHub Appを作らない。
      return HttpResponse.json({
        start_url: 'https://example.test/v1/github/manifest-start?state=' + 'a'.repeat(43),
      });
    },
    { dangerous: true },
  ),
  endpoint('post', '/github/sync', (state) => HttpResponse.json(status(state))),
  endpoint(
    'post',
    '/github/disconnect',
    (state) => {
      const app = status(state).app;
      if (!app) return missing();
      state.github = githubFixture('unconfigured');
      return HttpResponse.json({
        slug: app.slug,
        message:
          'GitHub の Settings → Developer settings → GitHub Apps から ' +
          app.slug +
          ' を削除してください',
      });
    },
    { dangerous: true },
  ),
];
