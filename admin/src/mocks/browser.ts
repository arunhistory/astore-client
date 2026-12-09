import { setupWorker } from 'msw/browser';
import { handlers } from './handlers';
const worker = setupWorker(...handlers);
let started: ReturnType<typeof worker.start> | undefined;
export function startMock() {
  return (started ??= worker
    .start({
      serviceWorker: { url: '/admin/mockServiceWorker.js', options: { scope: '/admin/' } },
      onUnhandledRequest(request, print) {
        const p = new URL(request.url).pathname;
        if (p.startsWith('/v1/') || p.startsWith('/admin/v1/') || p.startsWith('/dl/'))
          print.error();
      },
    })
    .catch((e) => {
      started = undefined;
      throw e;
    }));
}
