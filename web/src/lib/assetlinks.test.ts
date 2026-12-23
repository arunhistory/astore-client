import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';

// 22 §5A：パスキーのため、ストアアプリ（正式な鍵）をこのドメインに結ぶ。
describe('assetlinks.json', () => {
  it('ストアアプリと正式な鍵の指紋でパスキーを許す', () => {
    const path = fileURLToPath(
      new URL('../../static/.well-known/assetlinks.json', import.meta.url),
    );
    const [entry] = JSON.parse(readFileSync(path, 'utf8'));
    expect(entry.relation).toContain('delegate_permission/common.get_login_creds');
    expect(entry.target.package_name).toBe('com.arunhistory.store');
    expect(entry.target.sha256_cert_fingerprints).toEqual([
      'FD:E9:A3:CD:08:5B:CA:33:3E:04:8B:D3:D5:C0:85:09:B3:83:A4:BD:2C:82:85:23:B7:2C:DD:1D:CE:65:03:3A',
    ]);
  });
});
