# kidi JWT発行・閾値署名のポートとIssuerユースケース 実装計画

対応 Issue: Forgejo #9（https://git.kigawa.net/kigawa-net/keruta/issues/9）
全体設計: [doc/domain/kidi-design.md](../domain/kidi-design.md)

## 実装方針

Phase 4（ロードマップ「JWT 発行（issuer）と閾値署名のポート定義」）として、アプリケーションに渡す JWT のクレーム型・発行ポート・閾値署名ポートと、Issuer ユースケースをインフラ非依存で定義する。

- クレーム型 `KidiJwtClaims` は kidi-design.md §10 の JWT（iss / sub / aud / permissions / iat / exp / jti）をそのまま型にする
  - **iat / exp は JWT 仕様（RFC 7519 NumericDate）に従い秒で保持する**。コードベース内の他型（RevocationRecord 等）は秒ではなく epoch ms を使うため、変換はユースケース内で行い、型の上で秒と明示する
  - Global ID・個人情報はクレームに含めない。sub は ServiceScopedId（仮名ID）
- ポート:
  - `JwtIssuer.issue(claims)` — claims を compact JWT に変換して署名する
  - `ThresholdSigner.sign(message)` / `verify(message, signature)` — Verifier Network の t-of-n 閾値署名を抽象。**DKG・部分署名の収集・合成プロトコルは後続フェーズ**（今後の設計項目）で設計し、本フェーズは発行側から見た「署名と検証」だけを提供する
  - `JwtIdGenerator.generate()` — jti 生成（infra 実装は後続、テストは Fake）
- ユースケース `IssueJwtUseCase` — 入力検証 → claims 構築（秒変換、exp は繰り上げで必ず iat より後）→ `JwtIssuer` へ委譲
- 既存の型・実装は変更しない。新規モジュール・新規依存なし

## ファイル・クラス構成

追加するファイル（すべて新規）:

```
kidi/
├── kidi-domain/
│   └── src/commonMain/kotlin/net/kigawa/keruta/kidi/domain/
│       ├── err/KidiErr.kt                    # 追記: ServiceScopedIdInvalidErr / JwtValidityInvalidErr /
│       │                                      #        JwtIssueErr / ThresholdSignErr
│       └── jwt/
│           ├── KidiJwtClaims.kt              # @Serializable（iss/sub/aud/permissions/iat/exp/jti、秒）
│           ├── SignedJwt.kt                  # 署名済み JWT（opaque 文字列）
│           ├── JwtIssuer.kt                  # ポート: issue(claims)
│           ├── JwtIdGenerator.kt             # ポート: generate()
│           ├── ThresholdSignature.kt         # 閾値署名の値オブジェクト
│           └── ThresholdSigner.kt            # ポート: sign(message) / verify(message, signature)
│   └── src/commonTest/kotlin/net/kigawa/keruta/kidi/domain/jwt/
│       └── KidiJwtClaimsTest.kt              # JSON フィールド名・往復変換
└── kidi-usecase/
    ├── src/commonMain/kotlin/net/kigawa/keruta/kidi/usecase/jwt/
    │   └── IssueJwtUseCase.kt
    └── src/commonTest/kotlin/net/kigawa/keruta/kidi/usecase/jwt/
        └── IssueJwtUseCaseTest.kt
```

## 実装順序

1. **domain層**: KidiJwtClaims → SignedJwt / JwtIssuer / JwtIdGenerator / ThresholdSignature / ThresholdSigner → KidiErr 追記
2. **usecase層**: IssueJwtUseCase
3. **テスト**: KidiJwtClaimsTest（JSON 契約）と IssueJwtUseCaseTest（Fake）

## テスト方針

- `KidiJwtClaimsTest`（kidi-domain commonTest、kotlinx-serialization-json は serialize プラグイン経由で利用可）
  - シリアライズ結果のフィールド名が `iss` / `sub` / `aud` / `permissions` / `iat` / `exp` / `jti` であること（トークンの契約）
  - JSON からの往復変換が等価であること
- `IssueJwtUseCaseTest`（kidi-usecase commonTest、Fake JwtIssuer / JwtIdGenerator）
  - 設計書 §10 の例の時刻（iat 1797530400 / exp 1797530700）で秒変換されること
  - iss / sub / aud / permissions / jti が入力どおりの claims になること
  - jti が JwtIdGenerator 由来であること
  - exp が validForMs が1秒未満でも必ず iat より後であること
  - 空 subject / 空 audience / validForMs<=0 の入力でエラーになること
  - 署名済み JWT が返ること

検証コマンド: `./gradlew :kidi:kidi-domain:jvmTest :kidi:kidi-usecase:jvmTest`、`./gradlew ktlintFormat ktlintCheck`
