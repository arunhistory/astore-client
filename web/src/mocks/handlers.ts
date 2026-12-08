import {http,HttpResponse} from 'msw';
import {demo,detail,newUser,productId,dummyText,dummyFile,dummySha,mockReleaseFileId} from './data';
import type {User} from '../lib/model';
// テスト用の架空アカウント。実際の認証・永続化には使用しない。
let user:User|null={...newUser('library@example.test','ライブラリ試験'),email_verified:true},owned=true,logged=false;
let mockPassword='fixture-only-pass',busyOnce=false,expires=0,reauthAt=0;
const requireAuth=()=>auth()?undefined:error(401,'unauthenticated','ログインしてください');
const requireReauth=()=>requireAuth()??(Date.now()-reauthAt>600000?error(403,'reauth_required','再認証してください'):undefined);
const ticket='mock-only-ticket';
const error=(status:number,code:string,message:string)=>HttpResponse.json({error:{code,message,retry_after:null}},{status});
const auth=()=>logged&&user;
export const handlers=[
 http.post('/v1/auth/signup',async({request})=>{const b=await request.json() as {email:string;display_name:string;password:string};user=newUser(b.email,b.display_name);mockPassword=b.password;owned=false;logged=true;return new HttpResponse(null,{status:201})}),
 http.post('/v1/auth/verify-email',async({request})=>{const b=await request.json() as {token?:string};if(!user||b.token!=='mock-verify'||user.email_verified)return error(400,'invalid_request','確認リンクが無効です');user.email_verified=true;return new HttpResponse(null,{status:200})}),
 http.post('/v1/auth/resend-verification',()=>requireAuth()??new HttpResponse(null,{status:202})),
 http.post('/v1/auth/login',async({request})=>{const b=await request.json() as {email:string;password:string};if(b.email==='busy@example.test'&&!busyOnce){busyOnce=true;return HttpResponse.json({error:{code:'busy',message:'混雑しています',retry_after:1}},{status:503,headers:{'Retry-After':'1'}});}if(!user||b.email!==user.email||b.password!==mockPassword)return error(401,'invalid_credentials','メールアドレスまたはパスワードが違います');logged=true;reauthAt=0;return HttpResponse.json({user})}),
 http.post('/v1/auth/logout',()=>{logged=false;reauthAt=0;return new HttpResponse(null,{status:204})}),
 http.post('/v1/auth/password-reset/request',()=>new HttpResponse(null,{status:202})),
 http.post('/v1/auth/password-reset/confirm',()=>{logged=false;return new HttpResponse(null,{status:200})}),
 http.post('/v1/auth/reauth',async({request})=>{const denied=requireAuth();if(denied)return denied;const b=await request.json() as {password?:string};if(b.password!==mockPassword)return error(401,'invalid_credentials','再認証できませんでした');reauthAt=Date.now();return new HttpResponse(null,{status:200})}),
 http.get('/v1/me',()=>auth()?HttpResponse.json(user):error(401,'unauthenticated','ログインしてください')),
 http.patch('/v1/me',async({request})=>{if(!auth())return error(401,'unauthenticated','ログインしてください');const b=await request.json() as Partial<User>;if(user){if(b.display_name!==undefined)user.display_name=b.display_name;if(b.marketing_email!==undefined)user.marketing_email=b.marketing_email;}return new HttpResponse(null,{status:200})}),
 http.get('/v1/me/sessions',()=>auth()?HttpResponse.json([]):error(401,'unauthenticated','ログインしてください')),
 http.delete('/v1/me/sessions/:id',()=>requireAuth()??error(404,'not_found','見つかりません')),
 http.post('/v1/me/sessions/revoke-others',()=>requireAuth()??new HttpResponse(null,{status:204})),
 http.post('/v1/me/email',()=>requireReauth()??new HttpResponse(null,{status:202})),
 http.post('/v1/me/password',async({request})=>{const denied=requireReauth();if(denied)return denied;const b=await request.json() as {new_password?:string};if(!b.new_password||[...b.new_password].length<10||[...b.new_password].length>128)return error(400,'weak_password','パスワードは10〜128文字です');mockPassword=b.new_password;return new HttpResponse(null,{status:200})}),
 http.delete('/v1/me/identities/:provider',({params})=>{const denied=requireReauth();if(denied)return denied;if(!user?.identities.includes(String(params.provider)))return error(404,'not_found','連携がありません');if(!user.has_password&&user.identities.length===1)return error(409,'last_login_method','最後のログイン方法は解除できません');user.identities=user.identities.filter(p=>p!==params.provider);return new HttpResponse(null,{status:204})}),
 // TODO: 予約成功時の取消期限フィールド確定後に成功応答を追加する。
 http.post('/v1/me/delete',()=>requireReauth()??error(503,'maintenance','削除予約の応答仕様確定待ち')),
 http.post('/v1/me/delete/cancel',()=>requireAuth()??error(503,'maintenance','削除予約の応答仕様確定待ち')),
 http.post('/v1/support/suggest',()=>error(503,'maintenance','FAQ候補の応答仕様確定待ち')),
 http.get('/v1/apps',({request})=>{const q=new URL(request.url).searchParams;return HttpResponse.json((!q.get('q')||demo.name.includes(q.get('q')!))&&(!q.get('os')||demo.platforms.includes(q.get('os')!))&&(!q.get('genre')||q.get('genre')===demo.genre)&&q.get('price')!=='paid'?[demo]:[])}),
 http.get('/v1/apps/:slug',({params})=>params.slug===demo.slug?HttpResponse.json(detail(Boolean(auth()&&owned))):error(404,'not_found','見つかりません')),
 http.post('/v1/acquire',async({request})=>{if(!auth())return error(401,'unauthenticated','ログインしてください');if(!user?.email_verified)return error(403,'email_unverified','メールを確認してください');const b=await request.json() as {product_id:string};if(b.product_id!==productId)return error(404,'not_found','見つかりません');owned=true;return new HttpResponse(null,{status:200})}),
 http.get('/v1/library',()=>auth()?HttpResponse.json(owned?[{app:{slug:demo.slug,name:demo.name,icon_url:demo.icon_url},products:['mock-free'],builds:detail(true).builds.map(({platform,version_name})=>({platform,version_name})),acquired_at:'2026-01-01T00:00:00Z'}]:[]):error(401,'unauthenticated','ログインしてください')),
 http.post('/v1/downloads',async({request})=>{if(!auth())return error(401,'unauthenticated','ログインしてください');if(!user?.email_verified)return error(403,'email_unverified','メールを確認してください');if(!owned)return error(403,'no_entitlement','このアプリを入手していません');const b=await request.json() as {release_file_id:string};if(b.release_file_id!==mockReleaseFileId)return error(404,'not_found','見つかりません');expires=Date.now()+600000;return HttpResponse.json({url:'/dl/'+ticket,expires_at:new Date(expires).toISOString(),sha256:dummySha,size_bytes:dummyFile.length})}),
 http.get('/dl/:ticket',({params,request})=>{if(params.ticket!==ticket||Date.now()>=expires)return error(403,'no_entitlement','ダウンロード券が無効です');const range=request.headers.get('Range');const headers={'Content-Type':'application/octet-stream','Content-Disposition':'attachment; filename="astore-mock.txt"','Accept-Ranges':'bytes'};if(range){const m=/^bytes=(\d+)-(\d*)$/.exec(range);const start=m?Number(m[1]):-1,end=m&&m[2]?Math.min(Number(m[2]),dummyFile.length-1):dummyFile.length-1;if(start<0||start>=dummyFile.length||end<start)return new HttpResponse(null,{status:416,headers:{'Content-Range':'bytes */'+dummyFile.length}});return new HttpResponse(dummyText.slice(start,end+1),{status:206,headers:{...headers,'Content-Range':'bytes '+start+'-'+end+'/'+dummyFile.length}})}return new HttpResponse(dummyText,{headers})}),
 http.post('/v1/support/tickets',()=>error(503,'maintenance','チケット管理モックの完成待ち')),
 http.post('/v1/support/tickets/:number/messages',()=>requireAuth()??error(404,'not_found','チケットがありません')),
];