# kidi — Keruta 分散型ID基盤 全体設計

> **ステータス**: 設計案（2026-12 時点）
>
> **確定済みの中核**: グローバルID空間 / Client・Verifier の二層構造 / Verifier Network による JWT 発行 / ユーザーの追跡防止 / **事業者単位の分散**。
>
> 具体的な暗号技術、モジュール構成、認証プロトコルは現段階の設計案であり、実装フェーズごとに確定させる。実装フェーズの分割は「16. 実装ロードマップ」を参照。

---

## 1. 概要

kidi は、中央管理サーバーを必要としない、プライバシーを重視した分散型ID・認証・認可基盤。

単なるサーバー間分散ではなく、**独立した事業者（Operator）間で信頼・権限・データを分散するシステム**とする。
ネットワーク全体で共通の Identity を管理しながら、特定のユーザーがどのアプリケーションを利用しているか追跡できない構成を目指す。

- グローバルなID空間
- Client と Verifier の二層構造
- 事業者単位の分散（投票権・権限はノード数ではなく事業者単位）
- 分散 JWT 発行（複数事業者による閾値署名）
- 匿名認証
- 複数の認証方式（ユーザーが Verifier を選択）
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
│ Client Layer（アプリ接続）                             │
│  ┌──────────────┐ ┌──────────────┐ ┌──────────────┐         │
│  │ 事業者A       │ │ 事業者B       │ │ 事業者C       │         │
│  │ Client        │ │ Client        │ │ Client        │         │
│  └──────────────┘ └──────────────┘ └──────────────┘         │
│  Application Registry / Session Management /                 │
│  Authentication Flow / OIDC Gateway                          │
│                                                              │
│  ⇒ Anonymous Authentication Proof / JWT                      │
└──────────────────────────┬──────────────────────────────────┘
                           ▼
┌─────────────────────────────────────────────────────────────┐
│                       Verifier Network                       │
│  ┌─────────┐ ┌─────────┐ ┌─────────┐ ┌─────────┐            │
│  │事業者D   │ │事業者E   │ │事業者F   │ │事業者G   │            │
│  │Email     │ │OTP      │ │Passkey  │ │Public Key│            │
│  └─────────┘ └─────────┘ └─────────┘ └─────────┘            │
│  ┌─────────┐ ┌─────────┐                                     │
│  │事業者H   │ │事業者I   │  Distributed JWT Issuer            │
│  │Passkey  │ │Email     │  （複数事業者による共同署名）        │
│  └─────────┘ └─────────┘                                     │
│  （匿名認証証明の検証・閾値署名）                              │
└──────────────────────────┬──────────────────────────────────┘
                           ▼
┌─────────────────────────────────────────────────────────────┐
│              Global Identity State                            │
│  Identity Registry / Credential Registry / Revocation /      │
│  Authorization / Consensus / Operator Membership             │
│  （事業者間の分散合意）                                        │
│                                                              │
│                       P2P Network                            │
└─────────────────────────────────────────────────────────────┘
```

- **Client Layer / Verifier Network の各ブロックは、独立した事業者が運用する**（§3）。同じレイヤー内の複数事業者は互いに独立であり、単一事業者がレイヤー全体を支配しない。
- 設計資料で「Authenticator」と表記される層は、リポジトリでは **Client**（旧称 Authenticator、PR #16 で改名）に対応する。

各層の間にはプライバシー上の信頼境界を設ける（「12. プライバシーモデル」）。

---

## 3. 事業者モデル

各事業者は独立して keruta（kidi）に参加し、必要な機能を提供する。

```
Operator:
  id:            # 事業者の識別子
  publicKey:     # 事業者自身の公開鍵（参加・署名の検証に使用）
  nodes:         # 事業者が運用するノードの集合
  capabilities:  # 提供できる機能（client / verifier-email / verifier-otp / issuer など）
  status:        # active / suspended / revoked 等の参加状態
```

- 事業者は複数のノードや複数の認証方式を運用できる
- `capabilities` に応じて Client・Verifier・Issuer などの役割を担う
- 事業者の参加・離脱・失効は分散合意で管理する（§13）

### ノード数と事業者数の区別

**ノード数と事業者数は区別する。** 権限（分散合意での投票権、JWT 発行に参加できる閾値署名の資格）は**事業者単位**で付与する。

- 一つの事業者が大量のノードを運用しても、それによって過剰な投票権や JWT 発行権限を獲得できない
- ノードは事業者の内部リソースとして扱い、ネットワーク全体の権限計算には寄与しない

### 事業者単位の投票権

投票資格は `Operator.id`（= `publicKey`）単位で、**1 事業者 1 票**とする。票はノード数・capabilities の数・運用する Verifier の数に依存しない。

**投票の対象と閾値**:

| 決定 | 閾値 | 例 |
|---|---|---|
| 運用上の決定 | 過半数 | Verifier の参加承認、稼働状態の確認 |
| 重大な変更 | 2/3 以上 | 事業者の失効、閾値署名パラメータ（t, n）の変更、プロトコル仕様の変更 |
| 新規事業者の参加 | 過半数 | public key 単位の承認（重複登録の審査を含む） |

**決定の執行**: すべての決定は分散合意（§13）で記録し、Gossip でネットワーク全体に伝播する。単一ノードは決定を捏造・遅延できない。

**単一事業者による支配・スケール回避の防止**:

- 票は `Operator.id` 単位。同一組織が複数の Operator を登録して票を積む（sybil）ことは、参加承認時の public key 単位の審査と失効手続きで対処する
- 閾値署名の署名者集合も事業者単位で構成する: `n` = active 事業者数、`t = ⌈2n/3⌉`。ノードを増やしても t に必要な部分署名は事業者からしか得られない
- 各事業者は 1 回の発行要求に対して 1 部分署名のみ提出できるため、t を超える署名を 1 事業者だけで集められない（n ≥ 3、t ≥ 2）

## 4. 分散する対象

| 対象 | 分散方法 |
|---|---|
| 認証サービス | 複数事業者による Verifier 運用 |
| アプリ接続 | 複数 Client 事業者（設計資料の「Authenticator」） |
| ID 管理 | 事業者間の分散合意 |
| JWT 発行 | 複数事業者による閾値署名 |
| 認証情報 | 担当 Verifier による限定管理 |
| ネットワーク管理 | 事業者間の共同管理 |

---

## 5. Client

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

Global ID の保持と ServiceScopedId の導出は **Identity Client**（ユーザー端末上のコンポーネント）の責務であり、Client の責務ではない（§7 参照）。
Client は導出済みの ServiceScopedId と認証要求のみを受け取る。

---

## 6. Verifier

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

**保持データの制約**: 各 Verifier が永続状態に保持してよいのは、認証の識別子（credentialId）と公開検証材料のみである（§12 の全層共通の原則）。属性値（メールアドレス等）や秘密（OTP・秘密鍵等）は認証処理の間だけで扱う。

個別の Verifier と JWT 発行処理の間には、プライバシー上の信頼境界を設ける。

---

## 7. Identity モデル

ネットワーク全体で共通の ID 空間を持つ。

```
Identity
├── Global ID
├── Credentials
│   ├── Email
│   ├── OTP
│   └── Passkey
├── Memberships
├── Permission Bindings
└── Verifier Bindings（認証手段と担当事業者の参照、§8）
```

Identity の種類:

- User
- Organization
- Service
- Agent
- Device
- Node

**認証情報を変更しても Global ID は変化しない。**

Identity が保持するのは識別子（GlobalId・credentialId 等）のみで、属性値や秘密は持たない（§12 の全層共通の原則）。

### ID の分離

| ID | スコープ | 保持者 |
|---|---|---|
| Global ID | kidi ネットワーク全体 | Identity Client（ユーザー端末） |
| Service-scoped ID | アプリケーション単位 | Identity Client → Client（導出済みのみ） |
| Session ID | セッション単位 | Client |

アプリケーションには Global ID ではなく、サービス固有の仮名ID（Service-scoped ID）を公開する。

### 仮名IDの導出

仮名IDの導出は `ServiceScopedId = PseudonymDeriver(GlobalId, ApplicationId)` として行う。
想定実装は `HMAC-SHA256(鍵=GlobalId, メッセージ=ApplicationId)`（Phase 2）。

**Global ID を保持し導出を行うのは Identity Client**（ユーザー端末上のコンポーネント。クライアントSDKとして提供）であり、Client は Global ID を取得しない（§5 の制約）。
Identity Client は導出済みの ServiceScopedId のみを Client へ渡す。
この構成により、ネットワーク側どのノードにも Global ID は開示されない。

---

## 8. ユーザーの認証構成

ユーザー自身が利用する Verifier を選択できるようにする。

```
Identity
├── Email    → 事業者D の Email Verifier
├── OTP      → 事業者E の OTP Verifier
└── Passkey  → 事業者F の Passkey Verifier
```

- 認証手段（Email / OTP / Passkey 等）を**異なる事業者に分散**することで、一つの事業者の障害や侵害に対する耐性を高める
- ユーザーは利用する Verifier を選択・変更でき、特定事業者に依存しない
- 認証手段の追加・変更しても Global ID は変化しない（§7）

### Verifier の選択制

Identity は「どの認証手段をどの事業者が担当するか」の参照 **VerifierBinding** を保持する。

```
VerifierBinding:
  credentialId:   # 認証の識別子（§12 の原則により識別子のみ）
  verifierType:   # email / otp / passkey / public-key
  operatorId:     # 担当事業者（Operator.id）
```

- **登録・変更・削除はユーザー自身が行う**。特定事業者への固定はユーザーが解消でき、Global ID は変わらない（§7）
- 同じ `verifierType` に複数の Verifier（異なる事業者）を登録できる。1 つを主、残りを予備とし、障害・侵害時の切替えに使う
- **選択は認証時にユーザー（Identity Client）が行う**。Client（アプリ接続側）は利用する Verifier を指定できない（認証情報とアプリケーション利用情報の分離、§11）
- VerifierBinding の追加・変更・削除は失効管理と同じく分散合意（§13）で記録する。担当事業者はこの参照からのみ特定され、属性値はどこにも保存しない（§12）
- 担当事業者が障害・侵害を受けた場合、ユーザーは予備の Verifier に切り替え、旧 credential は失効する

---

## 9. 認証フロー

```
User            Identity Client   Application   Client      Verifier Network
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

## 10. JWT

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

発行フロー・鍵管理（DKG・エポック）の詳細は [kidi-protocols.md](kidi-protocols.md) §2 を参照。

---

## 11. 信頼モデル

- 単一事業者によるネットワーク支配を防ぐ
- 単一事業者による任意の JWT 発行を防ぐ
- 認証情報とアプリケーション利用情報を分離する
- 事業者の参加・離脱・失効を分散管理する
- 特定事業者に依存せず、認証手段や接続先を変更できるようにする

同一事業者が Client と Verifier を兼任する場合も、両者の情報を結び付けられない仕組みが必要になる（下記「兼任条件」）。

### 兼任条件（Client / Verifier の兼任）

兼任は禁止しない。**「同じ事業者が両方を運用しても、両側の情報を結び付けられない」ことを保証する条件**を満たすことを要求する。

1. **識別子空間の分離**: Client が扱うのは ServiceScopedId、Verifier が扱うのは credentialId であり、両者を結び付ける識別子をどちらの側も持たない（§5・§6・§12）
2. **署名の分離**: JWT は t-of-n の閾値署名（§3）。兼任事業者は 1 部分署名しか出せず、単独では発行できない。閾値の計算上も兼任事業者は 1 事業者として数えられる
3. **フローの分離**: 認証証明は Verifier Network の内部で扱い、Client へ渡るのは JWT と ServiceScopedId のみ（§9）。兼任事業者でも、自分の Client セッションと自分の Verifier が受け取った認証要求をプロトコル上で突き合わせられない
4. **透明性**: `capabilities` に兼任を明示し、分散合意の記録として監査可能にする（§3）
5. **検証**: 結び付け不可能性の保証は設計だけでは完結しない。ノード間の共謀や通信の相関分析に対する耐性は Phase 7（匿名資格情報）とあわせて検証する（§12）

---

## 12. プライバシーモデル

### 全層共通の原則: 認証の識別子以外は持たない

kidi のどの層でも、永続状態に保持してよいのは**認証の識別子**（GlobalId / ServiceScopedId / SessionId / applicationId / credentialId / jti / 認可コード等）と、検証に必要な**公開鍵などの公開検証材料**のみである。

- 個人情報（氏名・メールアドレス等の属性値）や秘密（パスワード、OTP、秘密鍵等）は、認証処理・導出の間だけ扱い、永続状態に残さない
- Verifier は属性値を保持せず、属性から導出される credentialId だけで認証に対応する（Phase 6 の設計方針、§6）
- 認可コードフローの一時状態（認可コード・SignedJwt の受け渡し）は、揮発的な（メモリ）または暗号化された保持を前提とする（infra 実装時に決定）
- 既存モデルは本原則に適合している（Identity / CredentialReference は識別子のみ。AuthSession の JWT 格納は上記の一時状態として扱う）

| 層 | 知っていること | 知らないこと |
|---|---|---|
| Application | サービス固有のID・許可された属性 | Global ID |
| Identity Client | Global ID・各アプリの ServiceScopedId（導出済み） | 認証情報の内部（Verifier 側） |
| Client | 利用先アプリケーション・セッション | 認証情報・Global ID |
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
匿名資格情報・ZKP・選択的属性開示のプロトコルは [kidi-privacy.md](kidi-privacy.md) に規定した。

---

## 13. 分散管理

| 項目 | 管理方法 |
|---|---|
| 事業者（Operator）の参加・離脱・失効 | 分散合意（§3） |
| Identity | 分散レジストリ |
| Credential 登録・失効 | 分散合意 |
| 個人情報 | 暗号化・限定的な保存 |
| JWT 署名鍵 | 閾値鍵管理（事業者単位） |
| ノード管理 | P2P・分散合意（権限計算には寄与しない） |
| 稼働情報 | Gossip |

固定された中央管理ノードを設置せず、安全性を優先する。

合意アルゴリズム（quorum・手順・投票との関係）の詳細は [kidi-protocols.md](kidi-protocols.md) §3 を参照。

---

## 14. Keruta の位置付け

| 一般的な分散認証基盤 | Keruta（kidi） |
|---|---|
| サーバー単位の冗長化 | 事業者単位の分散 |
| 単一組織による運営 | 複数組織による共同運営 |
| IdP によるユーザー管理 | グローバルな Identity 管理 |
| IdP による JWT 発行 | 事業者間の共同発行 |
| IdP が利用履歴を把握可能 | 利用履歴の追跡防止を目指す |

**事業者間で相互に信頼を必要とせず、暗号学的な証明と分散合意によって成立する共通 ID 基盤**とする。

---

## 15. モジュール構成案

実装は本リポジトリの KMP モジュール規約（`{module}/{module}-domain`, `{module}-usecase` 構成）に沿って段階的に追加する。論理構成は以下を想定。

```
keruta/
├── kidi/                      # 分散型ID基盤の本体（本設計の実装）
│   ├── kidi-domain/           # ID モデル・仮名ID導出ポート（Phase 1〜）
│   ├── kidi-usecase/          # 仮名ID導出等のユースケース（Phase 1〜）
│   ├── client/         # OIDC / OAuth ゲートウェイ（将来）
│   ├── verifier/              # email / otp / passkey / public-key（将来）
│   ├── issuer/                # JWT 発行・閾値署名（将来）
│   ├── privacy/               # 匿名資格情報・ZKP・仮名（将来）
│   └── network/               # identity / consensus / membership / operator（将来）
├── protocol/                  # kidi プロトコル定義（将来）
├── sdk/                       # クライアント SDK（将来）
└── core/                      # 共通コア（将来）
```

---

## 16. 実装ロードマップ

各 Phase は 1 つ以上の PR で実装する。レイヤー順（domain → usecase → infra → application）を守る。

| Phase | 内容 | 状態 |
|---|---|---|
| Phase 1 | kidi-domain / kidi-usecase: ID モデル（GlobalId / ServiceScopedId / SessionId / Identity）と仮名ID導出ユースケース | 完了（Forgejo PR #3） |
| Phase 2 | PseudonymDeriver の HMAC 実装（infra）、GlobalId 生成、Identity Client（クライアントSDK） | 完了（Forgejo PR #6、HMAC 実装・GlobalId 生成）|
| Phase 3 | Credential / Identity レジストリのポートとユースケース（登録・参照・失効） | 完了（Forgejo PR #8）|
| Phase 4 | JWT 発行（issuer）と閾値署名のポート定義 | 完了（Forgejo PR #10）|
| Phase 5 | Client（OIDC / OAuth ゲートウェイ、セッション管理） | 完了（Forgejo PR #12）|
| Phase 6 | Verifier 実装（email / otp / passkey / public-key / external） | 完了（6-1 email/OTP、6-2 public-key/passkey、6-3 external。Issue #19 / #21 / #23。署名検証・JWKS 検証の infra 実装と WebAuthn attestation は後続） |
| Phase 7 | 匿名資格情報・ZKP・選択的属性開示（privacy） | 一部実装（7-1: 匿名認証証明のプロトコルモデルと提示・検証フロー、7-2: 匿名資格情報のブラインド発行フロー、7-3: 述語開示、7-4: 失効アキュムレータと witness の提示検証統合。Issue #31 / #33 / #37 / #39。暗号方式の実装・述語 ZKP の proof・匿名通信は後続。設計は [kidi-privacy.md](kidi-privacy.md)） |
| Phase 8 | P2P ネットワーク・分散合意・事業者（Operator）/ノード管理（network） | 一部実装（8-1: 合意コア、8-2: オペレーション適用、8-3: インメモリトランスポートと4ノード統合テスト、8-4: view change（leader 切替）。Issue #25 / #27 / #29 / #35。実 P2P・DKG・lagging 同期は後続） |

---

## 17. 既存モジュールとの関係

- **kise / kicp**: 中央 idServer 間のフェデレーション（`IdentityId("{issuer}:{subject}")`）。kidi における External Verifier 連携の候補。kicp の IdentityId は中央サーバー前提の識別子であり、kidi の GlobalId とは別物。対応関係は Phase 6 で検討する。
- **kicl / kicl-web**: kidi 対応のクライアント（Identity Client / Client SDK の利用者）候補。

---

## 18. 今後の設計項目

- Client の参加条件
- Verifier の参加条件
- 匿名認証証明プロトコル → [kidi-privacy.md](kidi-privacy.md) で規定（Phase 7-1）

> 事業者単位の投票権（§3「事業者単位の投票権」）、Verifier の選択制（§8「Verifier の選択制」）、事業者の兼任条件（§11「兼任条件」）は詳細を規定済み。JWT 発行・閾値署名プロトコルと分散合意アルゴリズムは [kidi-protocols.md](kidi-protocols.md)、Identity の生成・登録・認証手段・復旧・失効は [kidi-identity-lifecycle.md](kidi-identity-lifecycle.md)、匿名認証証明・選択的属性開示は [kidi-privacy.md](kidi-privacy.md) に規定した。実装時の検証項目は各節と Phase 7 を参照。
