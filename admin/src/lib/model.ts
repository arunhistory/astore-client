export type ReleaseStatus='imported'|'verified'|'rejected'|'testing'|'rolling'|'live'|'halted'|'superseded';
export type ReleaseAction='approve'|'pause'|'resume'|'halt'|'rollback';
export const actionNames:Record<ReleaseAction,string>={approve:'本番承認',pause:'一時停止',resume:'再開',halt:'停止',rollback:'戻す'};
export function releaseActions(status:ReleaseStatus,paused?:boolean):ReleaseAction[]{switch(status){case 'verified':case 'testing':return ['approve'];case 'rolling':return [...(paused===undefined?[]:paused?['resume' as const]:['pause' as const]),'halt'];case 'live':return ['halt'];case 'halted':return ['rollback'];default:return [];}}
export function validTotp(code:string){return /^[0-9]{6}$/.test(code)}
export function requiresTotp(action:ReleaseAction){return ['approve','halt','rollback'].includes(action)}
export function validReason(reason:string){return reason.trim().length>0}
export function ticketQuery(status:string,category:string){return new URLSearchParams([['status',status],['category',category]].filter(([,v])=>v)).toString()}
export function securityQuery(severity:string){return new URLSearchParams(severity?{severity}:{}).toString()}
export function auditQuery(filters:{actor:string;action:string;from:string;to:string}){return new URLSearchParams(Object.entries(filters).filter(([,v])=>v)).toString()}
export function rolloutLabel(percent:5|20|100,nextAt:string|null){return {progress:percent+'%',next:percent===100?'完了':nextAt??'次回時刻の取得待ち'}}
export function needsTotpAgain(status:number){return status===403}
