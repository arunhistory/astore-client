import type {Summary,Detail,User} from '../lib/model';
export const productId='00000000-0000-4000-8000-000000000001';
export const demo:Summary={slug:'kingdom30',name:'30日王国',summary:'テスト用アプリ情報',icon_url:'',genre:'ゲーム',platforms:['android','windows'],price_from_jpy:0,is_free:true};
export const dummyText='A Store mock file only\n';
export const dummyFile=new TextEncoder().encode(dummyText);
export const dummySha='4f01e5c48f0e16a4c462d50a8f8d5faa307502d8f9bfc19ea4d575a5cf424e6d';
export const mockReleaseFileId='00000000-0000-4000-8000-000000000003';
export const detail=(owned:boolean):Detail=>({...demo,media:[],builds:['android','windows'].map(platform=>({platform,version_name:'0.0.0',size_bytes:dummyFile.length,sha256:dummySha,min_os:'',permissions:[],updated_at:'2026-01-01T00:00:00Z',available:true})),products:[{id:productId,sku:'mock-free',name:demo.name,platforms:demo.platforms,price_jpy:0,owned}],changelog:[]});
export const newUser=(email:string,display_name:string):User=>({id:'00000000-0000-4000-8000-000000000002',email,display_name,email_verified:false,identities:[],has_password:true,marketing_email:false,created_at:'2026-01-01T00:00:00Z'});