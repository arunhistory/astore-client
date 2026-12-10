import { expect, it } from 'vitest';
import { githubState, installationURL, manifestURL } from './github';
import { githubFixture } from '../mocks/github-fixture';
it('WP4F-04 未作成', () => {
  expect(githubState(githubFixture('unconfigured'))).toBe('unconfigured');
});
it('WP4F-05 作成済み', () => {
  expect(githubState(githubFixture('ready'))).toBe('ready');
  expect(installationURL('fixture')).toBe('https://github.com/apps/fixture/installations/new');
  expect(() => manifestURL('http://example.test/')).toThrow();
});
it('WP4F-06 hookずれ', () => {
  expect(githubState(githubFixture('warning'))).toBe('warning');
});
