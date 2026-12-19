# kidi — Keruta 分散型ID基盤 全体設計

> **ステータス**: 設計案（2026-12 時点）
>
> **確定済みの中核**: グローバルID空間 / Authenticator・Verifier の二層構造 / Verifier Network による JWT 発行 / ユーザーの追跡防止。
>
> 具体的な暗号技術、モジュール構成、認証プロトコルは現段階の設計案であり、実装フェーズごとに確定させる。実装フェーズの分割は「11. 実装ロードマップ」を参照。

---

## 1. 概要

kidi は、中央管理サーバーを必要としない、プライバシーを重視した分散型ID・認証・認可基盤。

ネットワーク全体で共通の Identity を管理しながら、特定のユーザーがどのアプリケーションを利用しているか追跡できない構成を目指す。

- グローバルなID空間
- Authenticator と Verifier の二層構造
- 分散 JWT 発行
- 匿名認証
- 複数の認証方式
- P2P による分散管理

---

## 2. 全体アーキテクチャ

```
┌─────────────────────────────────────────────────────────────┐
│  Web App / Mobile App / Service  (OIDC / OAuth 2.0 / API)   │
│  ┌───────────────────────────────────────────────────┐      │
│  │ Identity Client（ユーザー端末上のコンポーネント）  │      │
│  │   GlobalId を保持 / ServiceScopedId を導出        │      │
│  └───────────────────────────────────────────────────┘      │
└──────────────────────────┬──────────────────────────────────┘
                           ▼
┌─────────────────────────────────────────────────────────────┐
│                      Authenticator Layer                     │
│  ┌──────────────┐ ┌──────────────┐ ┌──────────────┐         │
│  │Authenticator1│ │Authenticator2│ │Authenticator3│         │
│  └──────────────┘ └──────────────┘ └──────────────┘         │
│  Application Registry / Session Management /                 │
│  Authentication Flow / OIDC Gateway                          │
│                                                              │
│  ⇒ Anonymous Authentication Proof / JWT                      │
└──────────────────────────┬──────────────────────────────────┘
                           ▼
┌─────────────────────────────────────────────────────────────┐
│                       Verifier Network                       │
│  Email Verifier / OTP Verifier / Passkey Verifier /          │
│  Public Key Verifier / Distributed JWT Issuer                │
│  （匿名認証証明の検証・閾値署名）                              │
└──────────────────────────┬──────────────────────────────────┘
                           ▼
┌─────────────────────────────────────────────────────────────┐
│                     Global Identity State                    │
│  Identity Registry / Credential Registry / Revocation /      │
│  Authorization / Consensus / Node Membership                 │
│                                                              │
│                       P2P Network                            │
└─────────────────────────────────────────────────────────────┘
```

各層の間にはプライバシー上の信頼境界を設ける（「8. プライバシーモデル」）。

---

## 3. Authenticator

アプリケーションと kidi を接続するインターフェース層。

### 責務

- アプリケーション管理
- OIDC / OAuth 2.0 対応
- 認証要求の受付
- 認証フローの制御
- セッション管理
- Verifier との通信
- JWT の受け渡し

### 制約

- JWT を発行できない
- ユーザーの認証情報を保持しない
- ユーザーの Global ID を取得しない
- 単独で認証を確定できない

### Identity Client との関係

Global ID の保持と ServiceScopedId の導出は **Identity Client**（ユーザー端末上のコンポーネント）の責務であり、Authenticator の責務ではない（§5 参照）。
Authenticator は導出済みの ServiceScopedId と認証要求のみを受け取る。

---

## 4. Verifier

ユーザーの認証手段を提供する層。

| 種類 | 責務 |
|---|---|
| Email Verifier | メールアドレス認証 |
| OTP Verifier | ワンタイムパスワード認証 |
| Passkey Verifier | 公開鍵資格情報による認証 |
| Public Key Verifier | 鍵による認証 |
| External Verifier | 外部認証基盤との連携（kise/kicp 連携候補） |

Verifier Network 全体では、以下を担当する。

- Identity 管理
- Credential 管理
- 認証証明の検証
- JWT の発行
- 失効管理
- 分散合意
- Verifier の参加・離脱管理

**保持データの制約**: 各 Verifier が永続状態に保持してよいのは、認証の識別子（credentialId）と公開検証材料のみである（§8 の全層共通の原則）。属性値（メールアドレス等）や秘密（OTP・秘密鍵等）は認証処理の間だけで扱う。

個別の Verifier と JWT 発行処理の間には、プライバシー上の信頼境界を設ける。

---

## 5. Identity モデル

ネットワーク全体で共通の ID 空間を持つ。

```
Identity
├── Global ID
├── Credentials
│   ├── Email
│   ├── OTP
│   └── Passkey
├── Memberships
└── Permission Bindings
```

Identity の種類:

- User
- Organization
- Service
- Agent
- Device
- Node

**認証情報を変更しても Global ID は変化しない。**

Identity が保持するのは識別子（GlobalId・credentialId 等）のみで、属性値や秘密は持たない（§8 の全層共通の原則）。

### ID の分離

| ID | スコープ | 保持者 |
|---|---|---|
| Global ID | kidi ネットワーク全体 | Identity Client（ユーザー端末） |
| Service-scoped ID | アプリケーション単位 | Identity Client → Authenticator（導出済みのみ） |
| Session ID | セッション単位 | Authenticator |

アプリケーションには Global ID ではなく、サービス固有の仮名ID（Service-scoped ID）を公開する。

### 仮名IDの導出

仮名IDの導出は `ServiceScopedId = PseudonymDeriver(GlobalId, ApplicationId)` として行う。
想定実装は `HMAC-SHA256(鍵=GlobalId, メッセージ=ApplicationId)`（Phase 2）。

**Global ID を保持し導出を行うのは Identity Client**（ユーザー端末上のコンポーネント。クライアントSDKとして提供）であり、Authenticator は Global ID を取得しない（§3 の制約）。
Identity Client は導出済みの ServiceScopedId のみを Authenticator へ渡す。
この構成により、ネットワーク側どのノードにも Global ID は開示されない。

---

## 6. 認証フロー

```
User            Identity Client   Application   Authenticator      Verifier Network
 │ ログイン          │                │              │                    │
 │─────────────────▶│ ServiceScopedId│              │                    │
 │                  │ 導出           │              │                    │
 │──────────────────────────────────▶│ 認証要求     │                    │
 │                  │                │─────────────▶│ 認証フロー開始      │
 │                  │                │              │───────────────────▶│
 │ Email / OTP / Passkey 認証        │              │                    │
 │◀─────────────────┼────────────────┼──────────────┼───────────────────▶│
 │                  │                │              │ 匿名化可能な認証証明│
 │                  │                │              │◀───────────────────│
 │                  │                │              │ JWT発行要求        │
 │                  │                │              │ （sub=ServiceScopedId）│
 │                  │                │              │───────────────────▶│
 │                  │                │              │ 証明検証・分散署名  │
 │                  │                │              │◀───────────────────│
 │                  │                │      JWT     │                    │
 │                  │                │◀─────────────│                    │
 │ ログイン完了      │                │              │                    │
 │◀─────────────────┼────────────────│              │                    │
```

このフローは、認証と JWT 発行を結び付けにくくする匿名資格情報の利用を想定した設計案。
認証に使った Verifier と JWT 発行を担当するノードが異なることで、相関を困難にする。

---

## 7. JWT

JWT の発行主体は Verifier Network とする。

```json
{
  "iss": "https://id.example.com",
  "sub": "service-scoped-identity",
  "aud": "application-id",
  "permissions": ["read"],
  "iat": 1797530400,
  "exp": 1797530700,
  "jti": "token-id"
}
```

- ネットワーク全体で共通の Issuer を使用
- Global ID は含めない
- 個人情報は原則として含めない
- サービスごとに異なる `sub` を使用
- 閾値署名によって単一ノードでの不正発行を防ぐ
- JWT は有効期限を持つ

---

## 8. プライバシーモデル

### 全層共通の原則: 認証の識別子以外は持たない

kidi のどの層でも、永続状態に保持してよいのは**認証の識別子**（GlobalId / ServiceScopedId / SessionId / applicationId / credentialId / jti / 認可コード等）と、検証に必要な**公開鍵などの公開検証材料**のみである。

- 個人情報（氏名・メールアドレス等の属性値）や秘密（パスワード、OTP、秘密鍵等）は、認証処理・導出の間だけ扱い、永続状態に残さない
- Verifier は属性値を保持せず、属性から導出される credentialId だけで認証に対応する（Phase 6 の設計方針、§4）
- 認可コードフローの一時状態（認可コード・SignedJwt の受け渡し）は、揮発的な（メモリ）または暗号化された保持を前提とする（infra 実装時に決定）
- 既存モデルは本原則に適合している（Identity / CredentialReference は識別子のみ。AuthSession の JWT 格納は上記の一時状態として扱う）

| 層 | 知っていること | 知らないこと |
|---|---|---|
| Application | サービス固有のID・許可された属性 | Global ID |
| Identity Client | Global ID・各アプリの ServiceScopedId（導出済み） | 認証情報の内部（Verifier 側） |
| Authenticator | 利用先アプリケーション・セッション | 認証情報・Global ID |
| Verifier | 自身が担当する認証情報 | 利用先アプリケーション |
| JWT Issuer | 匿名認証証明・サービス固有のID | Global ID |

追跡防止のため、以下の技術を検討する。

- ゼロ知識証明（ZKP）
- ブラインド署名
- 匿名資格情報
- サービス固有の仮名ID
- 選択的な属性開示
- 匿名通信・通信ログの最小化

これらはプライバシー上の設計目標であり、ノード間の共謀や通信の相関分析に対する耐性は今後検証する。

---

## 9. 分散管理

| 項目 | 管理方法 |
|---|---|
| Identity | 分散レジストリ |
| Credential 登録・失効 | 分散合意 |
| 個人情報 | 暗号化・限定的な保存 |
| JWT 署名鍵 | 閾値鍵管理 |
| ノード管理 | P2P・分散合意 |
| 稼働情報 | Gossip |

固定された中央管理ノードを設置せず、安全性を優先する。

---

## 10. モジュール構成案

実装は本リポジトリの KMP モジュール規約（`{module}/{module}-domain`, `{module}-usecase` 構成）に沿って段階的に追加する。論理構成は以下を想定。

```
keruta/
├── kidi/                      # 分散型ID基盤の本体（本設計の実装）
│   ├── kidi-domain/           # ID モデル・仮名ID導出ポート（Phase 1〜）
│   ├── kidi-usecase/          # 仮名ID導出等のユースケース（Phase 1〜）
│   ├── authenticator/         # OIDC / OAuth ゲートウェイ（将来）
│   ├── verifier/              # email / otp / passkey / public-key（将来）
│   ├── issuer/                # JWT 発行・閾値署名（将来）
│   ├── privacy/               # 匿名資格情報・ZKP・仮名（将来）
│   └── network/               # identity / consensus / membership（将来）
├── protocol/                  # kidi プロトコル定義（将来）
├── sdk/                       # クライアント SDK（将来）
└── core/                      # 共通コア（将来）
```

---

## 11. 実装ロードマップ

各 Phase は 1 つ以上の PR で実装する。レイヤー順（domain → usecase → infra → application）を守る。

| Phase | 内容 | 状態 |
|---|---|---|
| Phase 1 | kidi-domain / kidi-usecase: ID モデル（GlobalId / ServiceScopedId / SessionId / Identity）と仮名ID導出ユースケース | 完了（Forgejo PR #3） |
| Phase 2 | PseudonymDeriver の HMAC 実装（infra）、GlobalId 生成、Identity Client（クライアントSDK） | 完了（Forgejo PR #6、HMAC 実装・GlobalId 生成）|
| Phase 3 | Credential / Identity レジストリのポートとユースケース（登録・参照・失効） | 完了（Forgejo PR #8）|
| Phase 4 | JWT 発行（issuer）と閾値署名のポート定義 | 完了（Forgejo PR #10）|
| Phase 5 | Authenticator（OIDC / OAuth ゲートウェイ、セッション管理） | 本計画 |
| Phase 3 | Credential / Identity レジストリのポートとユースケース（登録・参照・失効） | 未着手 |
| Phase 4 | JWT 発行（issuer）と閾値署名のポート定義 | 未着手 |
| Phase 5 | Authenticator（OIDC / OAuth ゲートウェイ、セッション管理） | 未着手 |
| Phase 6 | Verifier 実装（email / otp / passkey / public-key / external） | 未着手 |
| Phase 7 | 匿名資格情報・ZKP・選択的属性開示（privacy） | 未着手 |
| Phase 8 | P2P ネットワーク・分散合意・ノード管理（network） | 未着手 |

---

## 12. 既存モジュールとの関係

- **kise / kicp**: 中央 idServer 間のフェデレーション（`IdentityId("{issuer}:{subject}")`）。kidi における External Verifier 連携の候補。kicp の IdentityId は中央サーバー前提の識別子であり、kidi の GlobalId とは別物。対応関係は Phase 6 で検討する。
- **kicl / kicl-web**: kidi 対応のクライアント（Identity Client / Authenticator SDK の利用者）候補。

---

## 13. 今後の設計項目

- Identity の生成・登録方法
- Authenticator の参加条件
- Verifier の参加条件
- Identity と Verifier の関連付け
- 複数の認証手段を組み合わせる方法
- 匿名認証証明プロトコル
- JWT 発行・閾値署名プロトコル
- 分散合意アルゴリズム
- アカウント復旧・認証情報の失効
