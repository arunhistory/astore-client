import {it,expect,vi} from 'vitest';import {api,ApiError,retryDelay} from './api';
const response=(status:number,code='busy',retry?:string)=>new Response(JSON.stringify({error:{code,message:'エラー',retry_after:null}}),{status,headers:retry===undefined?{}:{'Retry-After':retry}});
const ok=()=>new Response('{}');const cookie=()=> '__Host-astore_csrf=test-token';const sleep=vi.fn(async()=>{});
it('WP4-U01 更新にCSRFを付与',async()=>{const f=vi.fn(async(_p:RequestInfo|URL,_i?:RequestInit)=>ok());await api('/v1/me',{method:'PATCH'},{fetcher:f,cookie});expect(new Headers(f.mock.calls[0]?.[1]?.headers).get('X-CSRF-Token')).toBe('test-token')});
it('WP4-U02 GETにCSRFを付けない',async()=>{const f=vi.fn(async(_p:RequestInfo|URL,_i?:RequestInit)=>ok());await api('/v1/me',{}, {fetcher:f,cookie});expect(new Headers(f.mock.calls[0][1]?.headers).has('X-CSRF-Token')).toBe(false)});
it.each([['WP4-U03',401,'unauthenticated'],['WP4-U04',403,'no_entitlement'],['WP4-U05',404,'not_found'],['WP4-U06',409,'conflict'],['WP4-U07',429,'rate_limited'],['WP4-U08',503,'busy']] as const)('%s',async(_id,status,code)=>{await expect(api('/v1/me',{}, {fetcher:async()=>response(status,code),sleep:async()=>{}})).rejects.toMatchObject({status,detail:{code,message:'エラー'}})});
it('WP4-U09 再試行最大5回',async()=>{const f=vi.fn(async()=>response(503,'busy','1'));await expect(api('/v1/me',{}, {fetcher:f,sleep,random:()=>0})).rejects.toBeInstanceOf(ApiError);expect(f).toHaveBeenCalledTimes(6)});
it('WP4-U10 揺らぎ範囲',()=>{expect(retryDelay(10,()=>0)).toBe(10000);expect(retryDelay(10,()=>1)).toBe(12000)});
it('WP4-U11 成功で停止',async()=>{const f=vi.fn().mockImplementationOnce(async()=>response(429,'rate_limited','1')).mockImplementationOnce(async()=>ok());await api('/v1/me',{}, {fetcher:f,sleep});expect(f).toHaveBeenCalledTimes(2)});
