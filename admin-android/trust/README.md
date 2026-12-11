# サーバーTLSの中間CA

出典: https://letsencrypt.org/certificates/ および
https://github.com/letsencrypt/website/tree/366e9951d30ff173ade5e323cdbc98cf5e0676d4/static/certs

2026-12-11の発行中・予備中間CA（YE1〜3、YR1〜3）と、既発行証明書向けの
有効期限内の旧E5〜9、R10〜14を収録。公開証明書であり秘密鍵は含まない。

Androidの標準チェーン検証とホスト名検証に加え、対象ADMIN_HOSTの中間CAのSPKI
SHA-256をpinにする。新しい中間CAへの切り替え時は公式配布物を照合して更新する。
期限切れ・自己署名サーバー証明書を例外扱いしない。
