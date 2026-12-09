import type { Build, BuildFile, Platform } from './types';

// 第1段階の配布対象以外を選ばない。旧互換フィールドにはフォールバックしない。
export function downloadFile(build: Build | undefined): BuildFile | undefined {
  if (!build || build.status !== 'available' || !Array.isArray(build.files)) return undefined;
  if (build.platform !== 'android' && build.platform !== 'windows') return undefined;
  const arch = build.platform === 'windows' ? 'x64' : 'universal';
  const matches = build.files.filter((file) => file.arch === arch);
  return matches.length === 1 ? matches[0] : undefined;
}

export function downloadLabel(platform: Platform): string {
  return platform === 'windows' ? 'Windows をダウンロード' : 'Android にダウンロード';
}

export function minOS(build: Build): string {
  if (!downloadFile(build)) return '—';
  return build.platform === 'windows' ? 'Windows 10／11（64 ビット）' : (build.min_os ?? '—');
}
