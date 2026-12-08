import {http,HttpResponse} from 'msw';
let loggedIn=false;
const error=(status:number,code:string,message:string)=>HttpResponse.json({error:{code,message,retry_after:null}},{status});
const auth=()=>loggedIn?undefined:error(401,'unauthenticated','ログインしてください');
export const handlers=[
 http.post('/admin/v1/login',async({request})=>{const b=await request.json() as {email?:string;password?:string;totp?:string};if(!b.email?.endsWith('@example.test')||!b.password||!/^\d{6}$/.test(b.totp??''))return error(401,'invalid_credentials','認証に失敗しました');loggedIn=true;return new HttpResponse(null,{status:200})}),
 http.post('/admin/v1/logout',()=>{const denied=auth();if(denied)return denied;loggedIn=false;return new HttpResponse(null,{status:204})}),
 http.post('/admin/v1/totp/confirm',({request})=>auth()??(/^\d{6}$/.test(request.headers.get('X-TOTP')??'')?new HttpResponse(null,{status:200}):error(403,'reauth_required','TOTPを再入力してください'))),
 // ダッシュボード等の応答契約が未確定なので、未知の成功JSONは返さない。
 // TOTPが要求されるリリース操作は、未認証／形式不正を明示的に拒否する。
 ...(['approve','halt','rollback'] as const).map(action=>http.post('/admin/v1/releases/:rid/'+action,({request})=>auth()??(!/^\d{6}$/.test(request.headers.get('X-TOTP')??'')?error(403,'reauth_required','TOTPを再入力してください'):error(503,'maintenance','リリース状態の応答仕様確定待ち')))),
 http.all('/admin/v1/*',()=>auth()??error(503,'maintenance','モックの応答仕様確定待ち')),
];