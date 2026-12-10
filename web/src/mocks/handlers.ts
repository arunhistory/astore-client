import { storeAppHandlers } from './store-app';
import { authHandlers } from './auth';
import { catalogHandlers } from './catalog';
import { entitlementHandlers } from './entitlements';
import { supportHandlers } from './support';

import { configHandlers } from './config';

export const handlers = [
  ...configHandlers,
  ...storeAppHandlers,
  ...authHandlers,
  ...catalogHandlers,
  ...entitlementHandlers,
  ...supportHandlers,
];
