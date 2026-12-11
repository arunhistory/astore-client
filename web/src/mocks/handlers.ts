import { storeAppHandlers } from './store-app';
import { authHandlers } from './auth';
import { catalogHandlers } from './catalog';
import { entitlementHandlers } from './entitlements';
import { supportHandlers } from './support';

import { configHandlers } from './config';

import { drivenHandlers } from './driven';

export const handlers = [
  ...drivenHandlers,
  ...configHandlers,
  ...storeAppHandlers,
  ...authHandlers,
  ...catalogHandlers,
  ...entitlementHandlers,
  ...supportHandlers,
];
