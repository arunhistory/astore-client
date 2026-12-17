import { HttpResponse } from 'msw';
import { endpoint, invalid, missing } from './http';
import { launchItems, canSaveCheck, type LaunchCheck } from '../lib/payment-launch';

const initial: LaunchCheck[] = launchItems.map((item) => ({
  item,
  checked: false,
  checked_by: null,
  checked_at: null,
  note: '',
}));

function read(): LaunchCheck[] {
  try {
    return JSON.parse(sessionStorage.getItem('penace-launch-checks') ?? 'null') ?? initial;
  } catch {
    return initial;
  }
}

export const paymentHandlers = [
  endpoint('get', '/payments/launch-checks', () => HttpResponse.json({ items: read() })),
  endpoint(
    'put',
    '/payments/launch-checks/:item',
    async (state, { request, params }) => {
      const item = params.item;
      const rows = read();
      const old = rows.find((r) => r.item === item);
      if (!old) return missing();
      const body = (await request.json()) as { checked: boolean; note: string };
      if (typeof body.checked !== 'boolean' || typeof body.note !== 'string' ||
        !canSaveCheck(body.note, body.checked, false)) return invalid();
      const next = rows.map((row) => row.item === item ? {
        ...row,
        checked: body.checked,
        note: body.note,
        checked_at: new Date().toISOString(),
        checked_by: state.session.admin?.id ?? null,
      } : row);
      sessionStorage.setItem('penace-launch-checks', JSON.stringify(next));
      return HttpResponse.json({ items: next });
    },
    { dangerous: true },
  ),
];
