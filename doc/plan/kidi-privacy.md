# kidi 匿名認証証明（privacy）実装計画

対応 Issue: Forgejo #31（https://git.kigawa.net/kigawa-net/keruta/issues/31）
全体設計: [doc/domain/kidi-design.md](../domain/kidi-design.md)、[doc/domain/kidi-privacy.md](../domain/kidi-privacy.md)

## 実装方針

Phase 7（ロードマップ「匿名資格情報・ZKP・選択的属性開示（privacy）」）のうち、
**Phase 7-1 として匿名認証証明のプロトコルモデルと提示・検証フローを暗号方式から独立して定義する**。

- 対象: 提示チャレンジの発行、匿名提示の生成（選択的属性開示）、匿名提示の検証と消費
- 対象外（後続）: 暗号方式（BBS+ 等）の実装、述語 ZKP、失効アキュムレータ、匿名通信、DKG/JWKS 連携

### 設計上の制約（設計書から）

- **永続状態に保持するのは識別子と公開検証材料のみ**（kidi-design.md §12）。属性値は
  ポートへ渡す引数としてのみ扱い、チャレンジや検証結果に残さない
- 匿名資格情報（秘密・主張）は **端末（Identity Client）のみが保持** し、ネットワークへ送らない
- `AnonymousPresentation` / `VerifiedAnonymousProof` に credentialId / GlobalId / 安定仮名 /
  要求外の属性 / 相関可能な時刻を含めない（kidi-privacy.md §4-2）
- 提示チャレンジは **1 回限り・期限付き**。`audience` と `requestDigest` に束縛する
- エポックは現エポックのみ有効（一致しないチャレンジ・提示は拒否）
- 開示は要求された主張名のみ。過不足・重複は拒否。検証結果には **主張名だけ** を残す

### ポート（domain 層）

| ポート | 責務 |
|---|---|
| `PresentationChallengeRepository` | 提示チャレンジの保存・参照・削除（1 回限りの実現、揮発前提） |
| `PresentationIdGenerator` | 提示 ID 生成 |
| `PresentationNonceGenerator` | 使い捨て乱数生成 |
| `AnonymousProofGenerator` | 匿名提示 proof の生成（端末側、暗号処理は後続実装） |
| `AnonymousProofVerifier` | 現エポックの公開検証材料による proof の検証（暗号処理は後続実装） |
| `PresentationKeyRepository` | エポックごとの公開検証材料の取得 |

### ユースケース（usecase 層）

- `StartPresentationChallengeUseCase` — 入力検証（audience / requestDigest / 主張名 / 有効期間）
  → 現エポック取得（`EpochStore`）→ ID・nonce 生成 → チャレンジ保存
- `CreateAnonymousPresentationUseCase` — エポック一致確認 → 資格情報の主張から要求分だけ選択
  （不足はエラー）→ proof 生成 → `AnonymousPresentation` を返す（秘密は含まない）
- `VerifyAnonymousPresentationUseCase` — チャレンジ参照 → 期限 → 現エポック一致 → 開示要求一致
  → 検証鍵取得 → proof 検証（失敗ならチャレンジは残す）→ チャレンジ消費 →
  `VerifiedAnonymousProof` を返す

## ファイル・クラス構成

追加するファイル（すべて新規）:

```
kidi/
├── kidi-domain/
│   └── src/commonMain/kotlin/net/kigawa/keruta/kidi/domain/
│       ├── err/KidiErr.kt                    # 追記: privacy 系エラー 10 種
│       └── privacy/
│           ├── PresentationId.kt
│           ├── PresentationContext.kt
│           ├── AttributeClaim.kt
│           ├── DisclosureRequest.kt
│           ├── PresentationChallenge.kt
│           ├── AnonymousCredential.kt
│           ├── AnonymousPresentation.kt
│           ├── VerifiedAnonymousProof.kt
│           ├── PresentationChallengeRepository.kt
│           ├── PresentationIdGenerator.kt
│           ├── PresentationNonceGenerator.kt
│           ├── AnonymousProofGenerator.kt
│           ├── AnonymousProofVerifier.kt
│           └── PresentationKeyRepository.kt
│   └── src/commonTest/.../domain/privacy/
│       └── PrivacyModelTest.kt               # JSON 契約・相関禁止フィールドの検査
└── kidi-usecase/
    ├── src/commonMain/.../usecase/privacy/
    │   ├── StartPresentationChallengeUseCase.kt
    │   ├── CreateAnonymousPresentationUseCase.kt
    │   └── VerifyAnonymousPresentationUseCase.kt
    └── src/commonTest/
        ├── Fakes.kt                          # 追記: Fake 6 種
        └── privacy/
            ├── StartPresentationChallengeUseCaseTest.kt
            ├── CreateAnonymousPresentationUseCaseTest.kt
            └── VerifyAnonymousPresentationUseCaseTest.kt
```

ドキュメント:

- `doc/domain/kidi-privacy.md`（新規）— 匿名認証証明プロトコルの設計
- `doc/domain/kidi-design.md` — ロードマップ Phase 7 を一部実装に更新、§18 の参照追加
- `doc/domain/glossary.md` — 匿名資格情報・匿名認証証明・提示チャレンジ等の用語追加

## 実装順序

1. **domain 層**: モデル・ポート → KidiErr 追記 → JSON 契約テスト
2. **usecase 層**: StartPresentationChallenge → CreateAnonymousPresentation → VerifyAnonymousPresentation（Fakes 追加と並行）
3. **ドキュメント**: 設計書・計画書・ロードマップ・用語集

## テスト方針

- `PrivacyModelTest`（kidi-domain commonTest）
  - 各モデルの JSON フィールド名が仕様どおりで、往復変換が等価
  - `AnonymousPresentation` / `VerifiedAnonymousProof` の JSON に credentialId / globalId /
    credentialSecret / 開示主張の値が含まれない
- `StartPresentationChallengeUseCaseTest`
  - チャレンジが現エポック・生成 ID/nonce・有効期限で保存されること
  - 空の audience / requestDigest、空・重複の主張名、0 以下の有効期間でエラーになり保存されないこと
- `CreateAnonymousPresentationUseCaseTest`
  - 要求された主張だけが開示され、資格情報の余分な主張・秘密が提示に含まれないこと
  - 要求主張の不足 → `PresentationDisclosureMismatchErr`、エポック不一致 → `PresentationEpochInvalidErr`
  - proof 生成失敗・空 proof の扱い、空・重複主張の資格情報/要求の拒否
- `VerifyAnonymousPresentationUseCaseTest`
  - 正常検証で `VerifiedAnonymousProof` が返り（主張名のみ）、チャレンジが消費されること
  - 空 ID・空 proof・不明チャレンジ・期限切れ・エポック不一致・開示過不足/重複・検証鍵なし・
    proof 検証失敗の各エラーと、失敗時にチャレンジが残ること
  - 成功後の再使用（リプレイ）が `PresentationChallengeNotFoundErr` になること

検証コマンド: `env JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 LANG=C.utf8 LC_ALL=C.utf8 ./gradlew ktlintFormat ktlintCheck :kidi:kidi-domain:jvmTest :kidi:kidi-usecase:jvmTest`
