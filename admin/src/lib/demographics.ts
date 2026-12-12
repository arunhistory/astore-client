export const ages = [
  ['u13','13歳未満'],['13_17','13〜17歳'],['18_24','18〜24歳'],
  ['25_34','25〜34歳'],['35_44','35〜44歳'],['45_54','45〜54歳'],
  ['55p','55歳以上'],['unknown','不明'],
] as const;
export const genders = [['male','男性'],['female','女性'],['other','その他'],['none','回答しない'],['unknown','不明']] as const;
export const ageLabel = (band: string) => ages.find(([key]) => key === band)?.[1] ?? '不明';
export const countLabel = (count: number | null | undefined) => count == null ? '—' : String(count);
export type Filter = { from:string; to:string; metric:'acquires'|'downloads'; app_id:string };
export type Cell = { age_band:string; gender:string; count:number|null };
export type Cells = {cells:Cell[];total:number;masked:boolean};
export type Top = {app_id:string;slug:string;name:string;count:number|null};
export type Point = {period:string;count:number|null};
export type Granularity = 'day'|'week'|'month';
export function statsPath(filter:Filter, suffix = '', extra:Record<string,string> = {}) {
  return '/admin/v1/stats/demographics'+suffix+'?'+new URLSearchParams({...filter,...extra});
}
