export type OS = 'android' | 'windows' | 'mac' | 'iphone' | 'unknown';
export function detectOS(ua: string): OS {
  if (/Android/i.test(ua)) return 'android';
  if (/iPhone|iPad|iPod/i.test(ua)) return 'iphone';
  if (/Windows/i.test(ua)) return 'windows';
  if (/Macintosh|Mac OS/i.test(ua)) return 'mac';
  return 'unknown';
}
export type ButtonState = 'login' | 'acquire' | 'paid' | 'download' | 'unsupported' | 'halted';
export function buttonState(x: {
  loggedIn: boolean;
  owned: boolean;
  free: boolean;
  available: boolean;
  supported: boolean;
}): ButtonState {
  if (!x.supported) return 'unsupported';
  if (!x.available) return 'halted';
  if (!x.loggedIn) return 'login';
  if (x.owned) return 'download';
  return x.free ? 'acquire' : 'paid';
}
export function validPassword(value: string) {
  return [...value].length >= 10 && [...value].length <= 128;
}
export function validEmail(value: string) {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
}
export function validName(value: string) {
  return [...value].length >= 1 && [...value].length <= 40;
}
export function safeReturn(value: string | null): string {
  if (!value || !value.startsWith('/') || value.startsWith('//') || hasUnsafePathChar(value)) {
    return '/';
  }
  return value;
}
export function validateDownloadURL(value: string): string {
  if (!/^\/dl\/[A-Za-z0-9_-]+(?:\.[A-Za-z0-9_-]+)?$/.test(value))
    throw Error('ダウンロードURLが不正です');
  return value;
}

export function hasUnsafePathChar(value: string) {
  return Array.from(value).some((char) => {
    const code = char.charCodeAt(0);
    return code <= 32 || code === 127 || code === 92;
  });
}
