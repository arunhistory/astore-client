import { http, HttpResponse } from 'msw';
import { authHandlers } from './auth';
import { appHandlers } from './apps';
import { releaseHandlers } from './releases';
import { userHandlers } from './users';
import { supportHandlers } from './support';
import { operationsHandlers } from './operations';

import { githubHandlers } from './github';
import { adminDeviceHandlers } from './adminDevices';

import { demographicsHandlers } from './demographics';
import { drivenHandlers } from './driven';
import { paymentHandlers } from './payments';
import { wp30Handlers } from './wp30';

export const handlers = [
  ...demographicsHandlers,
  ...drivenHandlers,
  ...paymentHandlers,
  ...wp30Handlers,
  ...githubHandlers,
  ...adminDeviceHandlers,
  ...authHandlers,
  ...appHandlers,
  ...releaseHandlers,
  ...userHandlers,
  ...supportHandlers,
  ...operationsHandlers,
  http.get(
    '/admin/mock-image.svg',
    () =>
      new HttpResponse(
        '<svg xmlns="http://www.w3.org/2000/svg" width="120" height="80">' +
          '<rect width="120" height="80" fill="#ddd"/></svg>',
        { headers: { 'Content-Type': 'image/svg+xml' } },
      ),
  ),
];
