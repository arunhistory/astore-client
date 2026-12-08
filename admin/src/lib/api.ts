export class AdminError extends Error{constructor(public status:number,public code:string,message:string){super(message)}}
export function csrfToken(cookie:string){return cookie.split(';').map(v=>v.trim()).find(v=>v.startsWith('__Host-astore_csrf='))?.slice('__Host-astore_csrf='.length)}
export async function api<T>(path:string,method='GET',body?:unknown,totp?:string,fetcher=fetch):Promise<T>{
 if(!path.startsWith('/admin/v1/')||/[\\\u0000-\u0020\u007f]/.test(path)||!new URL(path,'https://astore.invalid').pathname.startsWith('/admin/v1/'))throw Error('管理APIパスが不正です');
 const headers=new Headers();if(['POST','PATCH','PUT','DELETE'].includes(method)){const token=csrfToken(typeof document==='undefined'?'':document.cookie);if(token)headers.set('X-CSRF-Token',token)}
 if(body!==undefined&&!(body instanceof FormData))headers.set('Content-Type','application/json');if(totp){if(!/^[0-9]{6}$/.test(totp))throw Error('TOTPは6桁です');headers.set('X-TOTP',totp);}
 const res=await fetcher(path,{method,headers,credentials:'same-origin',body:body===undefined?undefined:body instanceof FormData?body:JSON.stringify(body)});
 if(!res.ok){const data=await res.json().catch(()=>null);throw new AdminError(res.status,data?.error?.code??'',data?.error?.message??'通信エラー ('+res.status+')')}
 const text=await res.text();return (text?JSON.parse(text):undefined) as T;
}
export const endpoints={
 dashboard:'/admin/v1/dashboard',serverStatus:'/admin/v1/server-status',apps:'/admin/v1/apps',users:'/admin/v1/users',tickets:'/admin/v1/tickets',notices:'/admin/v1/notices',security:'/admin/v1/security-events',audit:'/admin/v1/audit-logs',legal:'/admin/v1/legal',
} as const;
function segment(id:string):string{if(!id||!/^[-0-9a-zA-Z]+$/.test(id))throw Error('対象IDが不正です');return encodeURIComponent(id)}
export function adminPaths(){
 return {
  app:(id:string)=>endpoints.apps+'/'+segment(id),
  releases:(id:string)=>endpoints.apps+'/'+segment(id)+'/releases',
  githubReleases:(id:string)=>endpoints.apps+'/'+segment(id)+'/github-releases',
  releaseAction:(id:string,action:import('./model').ReleaseAction)=>'/admin/v1/releases/'+segment(id)+'/'+action,
  user:(id:string)=>endpoints.users+'/'+segment(id),
  ticket:(id:string)=>endpoints.tickets+'/'+segment(id),
  legalConsents:(id:string)=>endpoints.legal+'/'+segment(id)+'/consents',
 };
}
export async function importRelease(appId:string,tag:string,send:typeof api=api){if(!tag.trim())throw Error('タグを選択してください');await send(adminPaths().releases(appId)+'/import','POST',{tag});}
export async function performReleaseAction(id:string,action:import('./model').ReleaseAction,totp:string|undefined,send:typeof api=api){
 const {requiresTotp,validTotp}=await import('./model');if(requiresTotp(action)&&!validTotp(totp??''))throw Error('TOTPを再入力してください');
 await send(adminPaths().releaseAction(id,action),'POST',undefined,totp);
}
