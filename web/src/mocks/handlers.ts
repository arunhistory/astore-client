import { storeAppHandlers } from './store-app';
import { authHandlers } from './auth';
import { catalogHandlers } from './catalog';
import { entitlementHandlers } from './entitlements';
import { supportHandlers } from './support';

export const handlers = [
  ...storeAppHandlers,
  ...authHandlers,
  ...catalogHandlers,
  ...entitlementHandlers,
  ...supportHandlers,
];
