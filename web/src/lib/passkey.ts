// パスキー（WebAuthn）の受け渡し。サーバーの options と結果は base64url（22 §5A）。

export type PasskeyOptions = {
  challenge_id: string;
  public_key: {
    challenge: string;
    rpId: string;
    timeout?: number;
    userVerification?: UserVerificationRequirement;
    allowCredentials?: { id: string; type: 'public-key' }[];
  };
};

export type PasskeyAssertion = {
  id: string;
  rawId: string;
  type: string;
  response: {
    clientDataJSON: string;
    authenticatorData: string;
    signature: string;
    userHandle: string;
  };
};

export function fromB64url(value: string): ArrayBuffer {
  const base = value.replace(/-/g, '+').replace(/_/g, '/');
  const text = atob(base + '='.repeat((4 - (base.length % 4)) % 4));
  const out = new Uint8Array(text.length);
  for (let i = 0; i < text.length; i++) out[i] = text.charCodeAt(i);
  return out.buffer;
}

export function toB64url(value: ArrayBuffer | null | undefined): string {
  if (!value) return '';
  let text = '';
  for (const byte of new Uint8Array(value)) text += String.fromCharCode(byte);
  return btoa(text).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

export function requestOptions(options: PasskeyOptions): CredentialRequestOptions {
  const key = options.public_key;
  return {
    publicKey: {
      challenge: fromB64url(key.challenge),
      rpId: key.rpId,
      timeout: key.timeout,
      userVerification: key.userVerification ?? 'required',
      allowCredentials: (key.allowCredentials ?? []).map((c) => ({
        id: fromB64url(c.id),
        type: c.type,
      })),
    },
  };
}

type AssertionLike = {
  id: string;
  rawId: ArrayBuffer;
  type: string;
  response: {
    clientDataJSON: ArrayBuffer;
    authenticatorData: ArrayBuffer;
    signature: ArrayBuffer;
    userHandle: ArrayBuffer | null;
  };
};

export function encodeAssertion(credential: AssertionLike): PasskeyAssertion {
  return {
    id: credential.id,
    rawId: toB64url(credential.rawId),
    type: credential.type,
    response: {
      clientDataJSON: toB64url(credential.response.clientDataJSON),
      authenticatorData: toB64url(credential.response.authenticatorData),
      signature: toB64url(credential.response.signature),
      userHandle: toB64url(credential.response.userHandle),
    },
  };
}

export const passkeySupported = () =>
  typeof window !== 'undefined' &&
  typeof window.PublicKeyCredential === 'function' &&
  !!navigator.credentials;

// 端末のパスキーで署名する。取り消されたら null。
export async function assert(options: PasskeyOptions): Promise<PasskeyAssertion | null> {
  try {
    const credential = await navigator.credentials.get(requestOptions(options));
    return credential ? encodeAssertion(credential as unknown as AssertionLike) : null;
  } catch (e) {
    if (e instanceof DOMException && (e.name === 'NotAllowedError' || e.name === 'AbortError'))
      return null;
    throw e;
  }
}

// W21：ランチャーの受け口（127.0.0.1 の番号）と券の形を確かめる。
export function launcherReturn(params: URLSearchParams) {
  const flow = params.get('flow');
  const ticket = params.get('ticket') ?? '';
  const port = Number(params.get('port'));
  if (flow !== 'login' && flow !== 'register') return null;
  if (!/^[0-9a-f-]{36}$/i.test(ticket)) return null;
  if (!Number.isInteger(port) || port < 1024 || port > 65535) return null;
  return { flow, ticket, port } as const;
}

export const launcherUrl = (port: number, code: string) =>
  'http://127.0.0.1:' + port + '/passkey?code=' + encodeURIComponent(code);
