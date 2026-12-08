export type ErrorBody={code:string;message:string;retry_after:number|null;fields?:Record<string,string>};
export class ApiError extends Error{constructor(public status:number,public detail:ErrorBody){super(detail.message);this.name='ApiError'}}
export const csrfToken=(cookie:string)=>cookie.split(';').map(v=>v.trim()).find(v=>v.startsWith('__Host-astore_csrf='))?.slice('__Host-astore_csrf='.length);
export const retryDelay=(seconds:number,random=Math.random)=>Math.max(0,seconds)*1000*(1+0.2*random());
type Options={fetcher?:typeof fetch;cookie?:()=>string;sleep?:(ms:number)=>Promise<void>;random?:()=>number;onRetry?:(seconds:number)=>void};
export async function api<T>(path:string,init:RequestInit={},opts:Options={}):Promise<T>{
 if(!path.startsWith('/v1/')||/[\\\u0000-\u0020\u007f]/.test(path)||!new URL(path,'https://astore.invalid').pathname.startsWith('/v1/'))throw new Error('APIパスが不正です');
 const headers=new Headers(init.headers),method=(init.method??'GET').toUpperCase();
 if(['POST','PUT','PATCH','DELETE'].includes(method)){const token=csrfToken(opts.cookie?.()??(typeof document==='undefined'?'':document.cookie));headers.delete('X-CSRF-Token');if(token)headers.set('X-CSRF-Token',token);}
 if(init.body&&!(init.body instanceof FormData))headers.set('Content-Type','application/json');
 const request=opts.fetcher??fetch, sleep=opts.sleep??(ms=>new Promise(r=>setTimeout(r,ms)));
 for(let attempt=0;;attempt++){
 if(init.signal?.aborted)throw init.signal.reason;
 const res=await request(path,{...init,method,headers,credentials:'same-origin'});
 if(res.ok){if(res.status===204||res.status===202&&res.headers.get('content-length')==='0')return undefined as T;const text=await res.text();return (text?JSON.parse(text):undefined) as T;}
 let detail:ErrorBody;try{detail=(await res.json()).error;if(!detail||typeof detail.message!=='string')throw Error();}catch{detail={code:'',message:'通信エラー ('+res.status+')',retry_after:null};}
 const h=res.headers.get('Retry-After');const seconds=h===null?NaN:/^\d+$/.test(h)?Number(h):Math.max(0,(Date.parse(h)-Date.now())/1000);
 if((res.status===429||res.status===503)&&attempt<5&&Number.isFinite(seconds)){const ms=retryDelay(seconds,opts.random);opts.onRetry?.(Math.ceil(ms/1000));await sleep(ms);continue;}
 throw new ApiError(res.status,detail);
 }
}
export const json=(method:string,body?:unknown):RequestInit=>({method,...(body===undefined?{}:{body:JSON.stringify(body)})});
export async function requestDeletion(password:string,send:typeof api=api):Promise<void>{
 if(!password)throw Error('再認証パスワードを入力してください');
 await send('/v1/auth/reauth',json('POST',{password}));
 await send('/v1/me/delete',json('POST'));
}
export async function issueDownload(releaseFileId:string,send:typeof api=api):Promise<import('./model').DownloadTicket>{
 if(!releaseFileId)throw Error('ダウンロードIDがありません');
 const result=await send<import('./model').DownloadTicket>('/v1/downloads',json('POST',{release_file_id:releaseFileId}));
 const {validateDownloadURL}=await import('./model');validateDownloadURL(result.url);return result;
}
