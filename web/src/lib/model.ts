export type OS='android'|'windows'|'mac'|'iphone'|'unknown';
export function detectOS(ua:string):OS{if(/Android/i.test(ua))return 'android';if(/iPhone|iPad|iPod/i.test(ua))return 'iphone';if(/Windows/i.test(ua))return 'windows';if(/Macintosh|Mac OS/i.test(ua))return 'mac';return 'unknown'}
export type ButtonState='login'|'acquire'|'paid'|'download'|'unsupported'|'halted';
export function buttonState(x:{loggedIn:boolean;owned:boolean;free:boolean;available:boolean;supported:boolean}):ButtonState{if(!x.supported)return 'unsupported';if(!x.available)return 'halted';if(!x.loggedIn)return 'login';if(x.owned)return 'download';return x.free?'acquire':'paid'}
export function validPassword(v:string){const n=[...v].length;return n>=10&&n<=128}
export function validEmail(v:string){return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v)}
export function validName(v:string){const n=[...v].length;return n>=1&&n<=40}
export function safeReturn(v:string|null):string{
 if(!v||!v.startsWith('/')||/[\\\u0000-\u0020\u007f]/.test(v))return '/';
 try{const origin='https://astore.invalid';const u=new URL(v,origin);if(u.origin!==origin||!/^\/(?:$|apps(?:\/|$)|library\/?$|account\/?$|notices(?:\/|$)|help(?:\/|$)|contact\/?$|legal(?:\/|$))/.test(u.pathname))return '/';return u.pathname+u.search+u.hash;}catch{return '/'}
}
export type Summary={slug:string;name:string;summary:string;icon_url:string;genre:string;platforms:string[];price_from_jpy:number;is_free:boolean};
export type Build={platform:string;version_name:string;size_bytes:number;sha256:string;min_os:string;permissions:string[];updated_at:string;available:boolean};
export type Product={id:string;sku:string;name:string;platforms:string[];price_jpy:number;owned:boolean};
export type Detail=Summary&{media:unknown[];builds:Build[];products:Product[];changelog:unknown[]};
export type User={id:string;email:string;email_verified:boolean;display_name:string;identities:string[];has_password:boolean;marketing_email:boolean;created_at:string};
export type Session={id:string;device_label:string;last_seen_at:string;country:string;current:boolean};
export type LibraryItem={app:{slug:string;name:string;icon_url:string};products:string[];builds:{platform:string;version_name:string}[];acquired_at:string};
export type DownloadTicket={url:string;expires_at:string;sha256:string;size_bytes:number};
export function validateDownloadURL(value:string):string{if(!/^\/dl\/[A-Za-z0-9_-]+$/.test(value))throw Error('ダウンロードURLが不正です');return value;}
