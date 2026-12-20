# kidi Verifier（email / OTP）チャレンジ・検証フロー 実装計画

対応 Issue: Forgejo #19（https://git.kigawa.net/kigawa-net/keruta/issues/19）
全体設計: [doc/domain/kidi-design.md](../domain/kidi-design.md)、[doc/domain/kidi-identity-lifecycle.md](../domain/kidi-identity-lifecycle.md)、[doc/domain/kidi-protocols.md](../domain/kidi-protocols.md)

## 実装方針

Phase 6（ロードマップ「Verifier 実装（email / otp / passkey / public-key / external）」）のうち、
**Phase 6-1 としてコード応答方式（email / OTP）のチャレンジ・検証フロー**をインフラ非依存で定義する。

- 対象: email / OTP（いずれも「コードを配信し、応答を検証する」方式のため共通フローで扱う）
- 対象外（後続フェーズ）: passkey / public-key / external（署名応答方式）、Verifier 間の通信、分散合意への記録（Phase 8）

### 設計上の制約（設計書から）

- **属性値は永続状態に残さない**（kidi-design.md §12）。メールアドレス等は dispatcher へ渡す引数としてのみ扱う
- Verifier が永続してよいのは **credentialId と公開検証材料のみ**（kidi-design.md §6）
  - チャレンジに保存するコードは**ハッシュ**（公開検証材料）とし、平文は保存しない
- credentialId は「属性から導出される識別子」（kidi-design.md §12）。導出は HMAC-SHA256（infra 実装）
- チャレンジは **1 回限り・期限付き**。検証成功で消費（削除）する
- 認証の主体はユーザーの選択する Verifier（kidi-design.md §8）。本フェーズは Verifier 内部のフローに限り、事業者ルーティングは後続

### ポート（domain 層）

| ポート | 責務 |
|---|---|
| `ChallengeRepository` | チャレンジの保存・参照・削除（1 回限りの実現） |
| `ChallengeDispatcher` | コードの配信（メール送信等）。**属性値はこの呼び出しの間だけ渡る** |
| `ChallengeCodeGenerator` | チャレンジコード生成（6 桁数字を想定） |
| `ChallengeCodeHasher` | コードのハッシュ化（保存はハッシュのみ） |
| `CredentialIdDeriver` | 属性 → credentialId の導出（種別を混ぜて別種別で衝突しない） |

### ユースケース（usecase 層）

- `StartChallengeUseCase` — 入力検証（EMAIL / OTP のみ対応、属性の空チェック）→ 属性の正規化（trim + 小文字）→ credentialId 導出 → コード生成 → ハッシュ化 → チャレンジ保存 → dispatcher へ配信
  - **コードは戻り値に含めない**（ユーザーへは dispatcher 経由でのみ届く）
- `VerifyChallengeUseCase` — チャレンジ参照（無ければ NotFound）→ 期限検査 → コード検証（ハッシュ一致）→ チャレンジ削除（消費）→ `AuthenticationProof` を返す

### infra 実装

| 実装 | 内容 |
|---|---|
| `HmacCredentialIdDeriver` | `Base64url(HMAC-SHA256(鍵, kind + "\\n" + 属性))`。鍵はコンストラクタ注入（再起動後も決定的） |
| `HmacChallengeCodeHasher` | `Base64url(HMAC-SHA256(鍵, code))`。平文保存しない |
| `SecureRandomChallengeCodeGenerator` | CryptoRand による 6 桁数字（1000000 未満、域外値は棄却サンプリング） |

## ファイル・クラス構成

追加するファイル（すべて新規）:

```
kidi/
├── kidi-domain/
│   └── src/commonMain/kotlin/net/kigawa/keruta/kidi/domain/
│       ├── err/KidiErr.kt                    # 追記: VerifierKindUnsupportedErr / VerifierTargetInvalidErr /
│       │                                      #        ChallengeNotFoundErr / ChallengeExpiredErr /
│       │                                      #        ChallengeCodeInvalidErr / ChallengeDispatchErr
│       └── verifier/
│           ├── ChallengeId.kt                # チャレンジ識別子
│           ├── Challenge.kt                  # チャレンジ（credentialId / codeHash / 期限）
│           ├── AuthenticationProof.kt        # 認証証明（credentialId / kind / 発行時刻）
│           ├── VerifierBinding.kt            # credentialId → 担当事業者（kidi-design.md §8）
│           ├── ChallengeRepository.kt        # ポート: save / find / delete
│           ├── ChallengeDispatcher.kt        # ポート: dispatch(kind, destination, code)
│           ├── ChallengeCodeGenerator.kt     # ポート: generate()
│           ├── ChallengeCodeHasher.kt        # ポート: hash(code)
│           └── CredentialIdDeriver.kt        # ポート: derive(kind, attribute)
│   └── src/commonTest/.../domain/verifier/
│       └── VerifierModelTest.kt              # JSON 契約（フィールド名・往復変換）
├── kidi-usecase/
│   ├── src/commonMain/.../kidi/usecase/verifier/
│   │   ├── StartChallengeUseCase.kt
│   │   └── VerifyChallengeUseCase.kt
│   └── src/commonTest/.../kidi/usecase/verifier/
│       ├── StartChallengeUseCaseTest.kt
│       └── VerifyChallengeUseCaseTest.kt
│   └── src/commonTest/.../kidi/usecase/Fakes.kt   # 追記: FakeChallengeRepository / FakeChallengeDispatcher /
│                                                  #        FakeChallengeCodeGenerator / FakeChallengeCodeHasher /
│                                                  #        FakeCredentialIdDeriver
└── kidi-infra/
    ├── src/commonMain/.../kidi/infra/verifier/
    │   ├── HmacCredentialIdDeriver.kt
    │   ├── HmacChallengeCodeHasher.kt
    │   └── SecureRandomChallengeCodeGenerator.kt
    └── src/commonTest/.../kidi/infra/verifier/
        ├── HmacCredentialIdDeriverTest.kt
        ├── HmacChallengeCodeHasherTest.kt
        └── SecureRandomChallengeCodeGeneratorTest.kt
```

## 実装順序

1. **domain 層**: ChallengeId → Challenge / AuthenticationProof / VerifierBinding → ポート 5 種 → KidiErr 追記
2. **usecase 層**: StartChallengeUseCase → VerifyChallengeUseCase（Fakes 追記と並行）
3. **infra 層**: HmacCredentialIdDeriver → HmacChallengeCodeHasher → SecureRandomChallengeCodeGenerator
4. **テスト**: domain JSON 契約 → usecase（正常系・期限切れ・再使用・種別対象外・空入力）→ infra（決定性・ハッシュ一致・コード形式）

## テスト方針

- `VerifierModelTest`（kidi-domain commonTest）
  - `Challenge` / `AuthenticationProof` / `VerifierBinding` の JSON フィールド名が仕様どおりで、往復変換が等価
- `StartChallengeUseCaseTest`（kidi-usecase commonTest、Fake 各ポート）
  - EMAIL / OTP でチャレンジが保存され、dispatcher にコードが渡ること
  - **戻り値・保存物に平文コードが含まれない**こと（保存は codeHash のみ）
  - 属性は正規化（trim + 小文字）され、異なる大文字小文字でも同一 credentialId になること
  - PASSKEY / PUBLIC_KEY / EXTERNAL は `VerifierKindUnsupportedErr`
  - 空の属性は `VerifierTargetInvalidErr`、dispatcher 失敗は `ChallengeDispatchErr`
- `VerifyChallengeUseCaseTest`
  - 正しいコードで `AuthenticationProof` が返り、チャレンジが消費されること
  - 誤コード → `ChallengeCodeInvalidErr`、期限切れ → `ChallengeExpiredErr`、不明・再使用 → `ChallengeNotFoundErr`
- infra テスト
  - 導出・ハッシュは同一入力で決定的、鍵が異なれば異なる値
  - コードは 6 桁数字（先頭 0 の桁も維持）

検証コマンド: `env JAVA_HOME=/home/kigawa/.local/share/jdks/temurin-25 LANG=C.utf8 LC_ALL=C.utf8 ./gradlew :kidi:kidi-domain:jvmTest :kidi:kidi-usecase:jvmTest :kidi:kidi-infra:jvmTest`、`./gradlew ktlintFormat ktlintCheck`

---

# Phase 6-2: 署名応答方式（public-key / passkey）の登録・認証フロー

対応 Issue: Forgejo #21（https://git.kigawa.net/kigawa-net/keruta/issues/21）

## 実装方針

Phase 6-1（email / OTP）に続く、**署名応答方式**の登録と認証をインフラ非依存で定義する。

- 対象: PUBLIC_KEY / PASSKEY（いずれも「公開鍵を登録し、チャレンジへの署名を検証する」方式のため共通フローで扱う）
- 対象外（後続）: WebAuthn の attestation / CBOR パース、external Verifier、Verifier 間の通信
- 設計上の制約
  - 保持するのは**公開検証材料（公開鍵）のみ**。秘密鍵はユーザー側（kidi-design.md §6・§12）
  - チャレンジは 1 回限り・期限付き。成功後に消費する
  - 所有証明（Proof of Possession）に成功するまで PublicKeyCredential は保存しない（kidi-identity-lifecycle.md §3-1）
  - credentialId は公開鍵から導出する（属性ではなく公開材料を入力にする）

## 型・ポート・ユースケース

| 区分 | 名前 | 内容 |
|---|---|---|
| 型 | `PublicKeyCredential` | credentialId / kind / algorithm / publicKey（公開検証材料のみ） |
| 型 | `RegistrationChallenge` | 登録チャレンジ。公開鍵・アルゴリズムを保持（公開材料のため保存可） |
| 型 | `AuthChallenge` | 認証チャレンジ。challengeId が署名対象メッセージになる |
| ポート | `PublicKeyCredentialRepository` | save / find |
| ポート | `RegistrationChallengeRepository` / `AuthChallengeRepository` | save / find / delete（1 回限り） |
| ポート | `SignatureVerifier` | 署名検証。**infra 実装は後続フェーズ**（JwtIssuer / ThresholdSigner と同じ扱い） |
| ユースケース | `StartRegistrationUseCase` → `CompleteRegistrationUseCase` | 登録チャレンジ発行 → 所有証明検証 → 保存 |
| ユースケース | `StartSignatureAuthUseCase` → `VerifySignatureAuthUseCase` | 認証チャレンジ発行 → 署名検証 → `AuthenticationProof` 発行 |

- 検証メッセージは `challengeId.value`（署名対象はチャレンジ識別子）
- 重複登録は `CredentialAlreadyRegisteredErr`、認証情報の消失は `CredentialNotFoundErr`
- 誤署名・空署名は `SignatureInvalidErr`（SignatureVerifier の Err をラップ）

## テスト方針

- `StartRegistrationUseCaseTest` — チャレンジ保存の内容、PASSKEY 対応、未対応種別、空の鍵 / アルゴリズム、期限
- `CompleteRegistrationUseCaseTest` — 成功時（保存・消費・検証メッセージ）、誤署名（登録も消費もされない）、期限切れ、不明 ID、重複登録、再使用
- `StartSignatureAuthUseCaseTest` — チャレンジ保存、不明 credential、空 ID、期限
- `VerifySignatureAuthUseCaseTest` — 証明発行・消費・検証メッセージ、誤署名、期限切れ、不明 ID、認証情報の消失、再使用
- `VerifierModelTest` — 新規 3 型の JSON 契約
- Fakes 追記: `FakePublicKeyCredentialRepository` / `FakeRegistrationChallengeRepository` / `FakeAuthChallengeRepository` / `FakeSignatureVerifier`

検証コマンドは Phase 6-1 と同じ。

---

# Phase 6-3: External Verifier（kise / KICP 連携）の検証ユースケース

対応 Issue: Forgejo #23（https://git.kigawa.net/kigawa-net/keruta/issues/23）

## 実装方針

Phase 6 の最終フェーズとして、外部認証基盤（kise / KICP）との連携をインフラ非依存で定義する
（kidi-design.md §6「External Verifier」・§17 の「Phase 6 で検討」に対する実装）。

- 外部 IdP が発行した ID トークンを検証する**ポート** `ExternalAssertionVerifier` を定義
  - infra 実装（JWKS 取得・署名検証）は後続フェーズ（SignatureVerifier と同じ扱い）
- ユースケース `VerifyExternalAssertionUseCase`
  - 検証 → **credentialId を KICP の IdentityId 形式（`"{issuer}:{subject}"`）から導出** → 失効照会（`CredentialRevocationRepository`）→ `AuthenticationProof` 発行
  - 失効済み credential の証明は発行しない（`CredentialRevokedErr`）
  - 検証失敗・空トークン・空 issuer/subject は `ExternalAssertionInvalidErr`
- credential の登録・Identity への関連付けは本ユースケースの責務外（既存の `AddCredentialUseCase` を使用）

## ファイル・クラス構成

```
kidi/
├── kidi-domain/
│   └── src/commonMain/.../domain/
│       ├── err/KidiErr.kt                    # 追記: ExternalAssertionInvalidErr / CredentialRevokedErr
│       └── verifier/
│           ├── ExternalIdentity.kt           # issuer / subject（KICP IdentityId に対応）
│           └── ExternalAssertionVerifier.kt  # ポート: verify(idToken)
│       └── revocation/CredentialRevocationRepository.kt  # KDoc 更新（照会を検証フローへ）
└── kidi-usecase/
    ├── src/commonMain/.../usecase/verifier/
    │   └── VerifyExternalAssertionUseCase.kt
    └── src/commonTest/.../usecase/
        ├── Fakes.kt                          # 追記: FakeExternalAssertionVerifier
        └── verifier/VerifyExternalAssertionUseCaseTest.kt
```

## テスト方針

- 検証成功で `EXTERNAL:issuer:subject` 形式の credentialId と証明が返ること
- 検証失敗 / 空トークン（verifier 不呼び出し）/ 空 issuer・subject → `ExternalAssertionInvalidErr`
- 失効済み credential → `CredentialRevokedErr`
