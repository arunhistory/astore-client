import { HttpResponse } from 'msw';
import { endpoint, missing } from './http';
import type { State } from './data';

function devices(state: State) {
  state.adminDevices ??= [
    {
      fingerprint: 'a'.repeat(64),
      label: '確認用端末',
      not_after: '2027-12-11T00:00:00Z',
      revoked_at: null,
      current: true,
    },
  ];
  return state.adminDevices;
}

export const adminDeviceHandlers = [
  endpoint('get', '/devices', (state) => HttpResponse.json({ items: devices(state) })),
  endpoint(
    'post',
    '/devices/:fingerprint/revoke',
    (state, { params }) => {
      const row = devices(state).find((device) => device.fingerprint === params.fingerprint);
      if (!row || row.revoked_at) return missing();
      row.revoked_at = new Date().toISOString();
      return new HttpResponse(null, { status: 204 });
    },
    { dangerous: true },
  ),
];
