export interface GitHubStatus {
  app: { slug: string; app_id: number; created_at: string } | null;
  installations: { installation_id: number; account: string; suspended: boolean }[];
  repos: { full_name: string; private: boolean }[];
  hook_url_ok: boolean;
}
export function githubState(status: GitHubStatus) {
  return !status.app ? 'unconfigured' : status.hook_url_ok ? 'ready' : 'warning';
}
export function installationURL(slug: string) {
  if (!/^[a-zA-Z0-9-]{1,100}$/.test(slug)) throw Error('App名が不正です');
  return 'https://github.com/apps/' + slug + '/installations/new';
}
export function manifestURL(value: string) {
  const url = new URL(value);
  if (
    url.protocol !== 'https:' ||
    url.username ||
    url.password ||
    url.port ||
    url.pathname !== '/v1/github/manifest-start' ||
    url.hash ||
    Array.from(url.searchParams.keys()).length !== 1 ||
    !/^[A-Za-z0-9_-]{43}$/.test(url.searchParams.get('state') ?? '')
  ) {
    throw Error('登録先URLが不正です');
  }
  return url.href;
}
