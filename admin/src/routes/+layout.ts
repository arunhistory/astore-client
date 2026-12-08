export const ssr=false;
export const prerender=false;
export async function load(){if(import.meta.env.MODE==='mock'){const {worker}=await import('../mocks/browser');await worker.start({serviceWorker:{url:'/admin/mockServiceWorker.js',options:{scope:'/admin/'}},onUnhandledRequest:'bypass'});}}