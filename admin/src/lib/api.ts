export class AdminError extends Error{constructor(public status:number,public code:string,message:string){super(message)}}
export function csrfToken(cookie:string){return cookie.split(';').map(v=>v.trim()).find(v=>v.startsWith('__Host-astore_csrf='))?.slice('__Host-astore_csrf='.length)}
export async function api<T>(path:string,method='GET',body?:unknown,totp?:string,fetcher=fetch):Promise<T>{
 if(!path.startsWith('/admin/v1/'))throw Error('管理APIパスが不正です');
 const headers=new Headers();if(['POST','PATCH','PUT','DELETE'].includes(method)){const token=csrfToken(document.cookie);if(token)headers.set('X-CSRF-Token',token)}
 if(body!==undefined&&!(body instanceof FormData))headers.set('Content-Type','application/json');if(totp)headers.set('X-TOTP',totp);
 const res=await fetcher(path,{method,headers,credentials:'same-origin',body:body===undefined?undefined:body instanceof FormData?body:JSON.stringify(body)});
 if(!res.ok){const data=await res.json().catch(()=>null);throw new AdminError(res.status,data?.error?.code??'',data?.error?.message??'通信エラー ('+res.status+')')}
 const text=await res.text();return (text?JSON.parse(text):undefined) as T;
}