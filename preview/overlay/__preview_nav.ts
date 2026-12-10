import { goto as kitGoto } from '$app/navigation';
type Opts = Parameters<typeof kitGoto>[1];
export function goto(path: string | URL, opts?: Opts) {
  if (typeof path === 'string' && path.startsWith('/')) {
    const p = path.replace(/^\/admin(?=\/|$|\?)/, '') || '/';
    return kitGoto('#' + (p.startsWith('/') ? p : '/' + p), opts);
  }
  return kitGoto(path, opts);
}
