import {http,HttpResponse} from 'msw';
import {demo,detail,newUser,productId} from './data';
import type {User} from '../lib/model';
let user:User|null=null,owned=false,logged=false;
const error=(status:number,code:string,message:string)=>HttpResponse.json({error:{code,message,retry_after:null}},{status});
const auth=()=>logged&&user;
export const handlers=[
 http.post('/v1/auth/signup',async({request})=>{const b=await request.json() as {email:string;display_name:string};user=newUser(b.email,b.display_name);logged=true;return new HttpResponse(null,{status:201})}),
 http.post('/v1/auth/verify-email',()=>{if(user)user.email_verified=true;return new HttpResponse(null,{status:200})}),
 http.post('/v1/auth/resend-verification',()=>new HttpResponse(null,{status:202})),
 http.post('/v1/auth/login',async({request})=>{const b=await request.json() as {email:string};if(!user||b.email!==user.email)return error(401,'invalid_credentials','メールアドレスまたはパスワードが違います');logged=true;return HttpResponse.json({user})}),
 http.post('/v1/auth/logout',()=>{logged=false;return new HttpResponse(null,{status:204})}),
 http.post('/v1/auth/password-reset/request',()=>new HttpResponse(null,{status:202})),
 http.post('/v1/auth/password-reset/confirm',()=>{logged=false;return new HttpResponse(null,{status:200})}),
 http.post('/v1/auth/reauth',()=>auth()?new HttpResponse(null,{status:200}):error(401,'unauthenticated','ログインしてください')),
 http.get('/v1/me',()=>auth()?HttpResponse.json(user):error(401,'unauthenticated','ログインしてください')),
 http.patch('/v1/me',async({request})=>{if(!auth())return error(401,'unauthenticated','ログインしてください');const b=await request.json() as Partial<User>;if(user){if(b.display_name!==undefined)user.display_name=b.display_name;if(b.marketing_email!==undefined)user.marketing_email=b.marketing_email;}return new HttpResponse(null,{status:200})}),
 http.get('/v1/me/sessions',()=>auth()?HttpResponse.json([]):error(401,'unauthenticated','ログインしてください')),
 http.delete('/v1/me/sessions/:id',()=>new HttpResponse(null,{status:204})),
 http.post('/v1/me/sessions/revoke-others',()=>new HttpResponse(null,{status:204})),
 http.post('/v1/me/email',()=>new HttpResponse(null,{status:202})),
 http.post('/v1/me/password',()=>new HttpResponse(null,{status:200})),
 http.delete('/v1/me/identities/:provider',()=>error(409,'conflict','連携を解除できません')),
 http.post('/v1/me/delete/cancel',()=>new HttpResponse(null,{status:200})),
 http.get('/v1/apps',({request})=>{const q=new URL(request.url).searchParams;return HttpResponse.json((!q.get('q')||demo.name.includes(q.get('q')!))&&(!q.get('os')||demo.platforms.includes(q.get('os')!))&&(!q.get('genre')||q.get('genre')===demo.genre)&&q.get('price')!=='paid'?[demo]:[])}),
 http.get('/v1/apps/:slug',({params})=>params.slug===demo.slug?HttpResponse.json(detail(Boolean(auth()&&owned))):error(404,'not_found','見つかりません')),
 http.post('/v1/acquire',async({request})=>{if(!auth())return error(401,'unauthenticated','ログインしてください');if(!user?.email_verified)return error(403,'email_unverified','メールを確認してください');const b=await request.json() as {product_id:string};if(b.product_id!==productId)return error(404,'not_found','見つかりません');owned=true;return new HttpResponse(null,{status:200})}),
 http.get('/v1/library',()=>auth()?HttpResponse.json(owned?[{app:{slug:demo.slug,name:demo.name,icon_url:demo.icon_url},products:['mock-free'],builds:detail(true).builds.map(({platform,version_name})=>({platform,version_name})),acquired_at:'2026-01-01T00:00:00Z'}]:[]):error(401,'unauthenticated','ログインしてください')),
 http.post('/v1/support/tickets',()=>HttpResponse.json({number:'MOCK-1'},{status:201})),
 http.post('/v1/support/tickets/:number/messages',()=>new HttpResponse(null,{status:201})),
];