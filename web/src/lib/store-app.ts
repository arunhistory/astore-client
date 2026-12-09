export type BrowserDevice = 'android' | 'iphone' | 'pc';

export function browserDevice(ua: string): BrowserDevice {
  if (/Android/i.test(ua)) return 'android';
  if (/iPhone|iPad|iPod/i.test(ua)) return 'iphone';
  return 'pc';
}

const exceptions = new Set([
  '/get-app',
  '/app-login',
  '/login',
  '/signup',
  '/signup/google',
  '/verify',
  '/reset',
  '/reset/confirm',
  '/account/email/confirm',
  '/contact',
]);

export function mobileRedirect(path: string, device: BrowserDevice) {
  if (device === 'pc') return false;
  const clean = path.replace(/\/+$/, '') || '/';
  return (
    !exceptions.has(clean) &&
    !['/legal', '/notices', '/help'].some(
      (prefix) => clean === prefix || clean.startsWith(prefix + '/'),
    )
  );
}

export function appParam(value: string | null): value is string {
  return value !== null && /^[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]$/.test(value);
}

export function handoffURL(value: string, state: string) {
  const parsed = new URL(value);
  const code = parsed.searchParams.get('code');
  if (
    !appParam(code) ||
    !appParam(state) ||
    value !== 'astore://login?code=' + code + '&state=' + state
  ) {
    throw Error('アプリへの戻り先が不正です');
  }
  return value;
}

export interface StoreAppBuild {
  version_name: string;
  version_code: number;
  release_file_id: string;
  size_bytes: number;
  sha256: string;
  signer_sha256: string;
  min_os: string | null;
}
