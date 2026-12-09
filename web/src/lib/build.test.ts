import { expect, it } from 'vitest';
import { downloadFile, downloadLabel, minOS } from './build';
import type { Build } from './types';

const windows: Build = {
  platform: 'windows',
  status: 'available',
  files: [{ release_file_id: 'x64-file', arch: 'x64', size_bytes: 123, sha256: 'abc', version_code: null, signer_sha256: null }],
    version_code: null,
    signer_sha256: null,
  release_file_id: 'legacy-id',
  version_name: '1.2.3',
  size_bytes: 999,
  sha256: 'legacy-hash',
    version_code: null,
    signer_sha256: null,
  min_os: 'Windows 10',
  permissions: [],
  updated_at: null,
  channel: 'live',
};

it('WP4D-X-ARCH01 Windows は files の x64 だけを使う', () => {
  expect(downloadFile(windows)?.release_file_id).toBe('x64-file');
  expect(downloadLabel('windows')).toBe('Windows をダウンロード');
  expect(minOS(windows)).toBe('Windows 10／11（64 ビット）');
  expect(downloadFile({ ...windows, files: [] })).toBeUndefined();
  expect(
    downloadFile({ ...windows, files: [{ ...windows.files[0], arch: 'universal' }] }),
  ).toBeUndefined();
  expect(downloadFile({ ...windows, files: [...windows.files, ...windows.files] })).toBeUndefined();
});

it('WP4D-X-ARCH02 Android universal のみ、停止中は選択しない', () => {
  const android: Build = {
    ...windows,
    platform: 'android',
    files: [{ ...windows.files[0], arch: 'universal', release_file_id: 'apk' }],
  };
  expect(downloadFile(android)?.release_file_id).toBe('apk');
  expect(downloadLabel('android')).toBe('Android にダウンロード');
  expect(downloadFile({ ...android, status: 'halted' })).toBeUndefined();
  expect(downloadFile({ ...android, files: windows.files })).toBeUndefined();
});
