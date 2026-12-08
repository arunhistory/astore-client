export const ssr=false;
export const prerender=false;
export async function load(){
 if(import.meta.env.MODE==='mock'){const {worker}=await import('../mocks/browser');await worker.start({onUnhandledRequest(request,print){const p=new URL(request.url).pathname;if(p.startsWith('/v1/')||p.startsWith('/dl/')||p.startsWith('/admin/v1/'))print.error();}});}
}