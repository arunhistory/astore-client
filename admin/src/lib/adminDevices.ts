export interface AdminDevice {
  /** 端末鍵のSPKI SHA-256。証明書単体の指紋ではない。 */
  fingerprint: string;
  label: string;
  not_after: string;
  revoked_at: string | null;
  current: boolean;
}
