import type { Filter, Cell, Granularity } from './demographics';
export function countLabel(count: number | null | undefined): string;
export function statsPath(filter: Filter, suffix?: string, extra?: Record<string, string>): string;
export function topPath(filter: Filter, cell: Cell): string;
export function seriesPath(filter: Filter, granularity: Granularity, selected: Cell | null): string;
