import { describe, expect, it } from 'vitest';
import { encodeAssertion, fromB64url, launcherReturn, launcherUrl, toB64url } from './passkey';

const ticket = '00000000-0000-4000-8000-0000000000aa';

describe('パスキーの受け渡し', () => {
  it('base64url を行き来できる（= を付けない）', () => {
    const bytes = new Uint8Array([0xfb, 0xff, 0x00, 0x10]).buffer;
    expect(toB64url(bytes)).toBe('-_8AEA');
    expect(new Uint8Array(fromB64url('-_8AEA'))).toEqual(new Uint8Array(bytes));
  });
  it('結果をサーバーの形にする（userHandle が無ければ空）', () => {
    const b = (n: number) => new Uint8Array([n]).buffer;
    expect(
      encodeAssertion({
        id: 'AQ',
        rawId: b(1),
        type: 'public-key',
        response: {
          clientDataJSON: b(2),
          authenticatorData: b(3),
          signature: b(4),
          userHandle: null,
        },
      }),
    ).toEqual({
      id: 'AQ',
      rawId: 'AQ',
      type: 'public-key',
      response: { clientDataJSON: 'Ag', authenticatorData: 'Aw', signature: 'BA', userHandle: '' },
    });
  });
  it('W21 は形の正しい券と 1024〜65535 の受け口だけ受ける', () => {
    const q = (s: string) => new URLSearchParams(s);
    expect(launcherReturn(q(`flow=login&ticket=${ticket}&port=50123`))).toEqual({
      flow: 'login',
      ticket,
      port: 50123,
    });
    expect(launcherReturn(q(`flow=login&ticket=${ticket}&port=80`))).toBeNull();
    expect(launcherReturn(q(`flow=login&ticket=x&port=50123`))).toBeNull();
    expect(launcherReturn(q(`flow=other&ticket=${ticket}&port=50123`))).toBeNull();
    expect(launcherUrl(50123, 'a b')).toBe('http://127.0.0.1:50123/passkey?code=a%20b');
  });
});
