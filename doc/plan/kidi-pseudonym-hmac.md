# kidi 仮名ID導出HMAC実装・GlobalId生成 実装計画

対応 Issue: Forgejo #5（https://git.kigawa.net/kigawa-net/keruta/issues/5）
全体設計: [doc/domain/kidi-design.md](../domain/kidi-design.md)

## 実装方針

Phase 1（[kidi-identity-domain.md](kidi-identity-domain.md)）で定義した `PseudonymDeriver` ポートの実装（infra 層）と、GlobalId の生成を追加する。

- 新規 KMP モジュール `:kidi:kidi-infra`（JVM + JS）を作成する。Identity Client（ユーザー端末側コンポーネント）がローカルで仮名IDを導出できるようにするため、JVM・JS 双方で動く純 Kotlin 実装とする
- 依存ライブラリは KotlinCrypto（Kotlin Multiplatform 純 Kotlin 実装・同期 API）を採用:
  - `org.kotlincrypto.macs:hmac-sha2:0.8.0`（HmacSHA256）
  - `org.kotlincrypto.random:crypto-rand:0.6.0`（CryptoRand: プラットフォームの暗号学的乱数源）
  - バージョンは `buildSrc/src/main/kotlin/Version.kt` で一元管理する
- 導出式: `ServiceScopedId = Base64url(HMAC-SHA256(鍵 = GlobalId 文字列の UTF-8 バイト, メッセージ = ApplicationId 文字列の UTF-8 バイト))`
  - 鍵は GlobalId 文字列そのもの（256 ビット乱数を Base64url エンコードした 43 文字）とし、GlobalId の型は Phase 1 のまま文字列のみを保持する（生バイトは持たない）
  - 出力は 32 バイトダイジェストを Base64url・パディングなし（43 文字）でエンコード
- GlobalId 生成は domain 層にポート `GlobalIdGenerator` を追加し、infra で `CryptoRand` による実装（`SecureRandomGlobalIdGenerator`）を提供する（kicp の `RegisterTokenGenerator` ポートと同パターン）
- 導出は決定的（同一入力 → 同一出力）。鍵素材をインスタンスに保持しない

## ファイル・クラス構成

追加するファイル（すべて新規）:

```
kidi/
├── kidi-domain/
│   └── src/commonMain/kotlin/net/kigawa/keruta/kidi/domain/identity/
│       └── GlobalIdGenerator.kt             # ポート: generate(): GlobalId
└── kidi-infra/
    ├── build.gradle.kts
    ├── src/commonMain/kotlin/net/kigawa/keruta/kidi/infra/
    │   ├── identity/
    │   │   └── SecureRandomGlobalIdGenerator.kt
    │   └── pseudonym/
    │       └── HmacPseudonymDeriver.kt
    └── src/commonTest/kotlin/net/kigawa/keruta/kidi/infra/
        ├── identity/
        │   └── SecureRandomGlobalIdGeneratorTest.kt
        └── pseudonym/
            └── HmacPseudonymDeriverTest.kt

変更するファイル:
- buildSrc/src/main/kotlin/Version.kt   # KOTLINCRYPTO_HMAC_SHA2 / KOTLINCRYPTO_CRYPTO_RAND 追加
- settings.gradle.kts                   # kidi グループに infra を追加
- doc/domain/kidi-design.md             # ロードマップの Phase 2 を完了に更新
```

## 実装順序

1. **Version.kt**: KotlinCrypto のバージョン定数を追加
2. **settings.gradle.kts**: kidi グループに `includeIfExists("infra")` を追加
3. **domain層**: `GlobalIdGenerator` ポートを追加
4. **infra層**: `HmacPseudonymDeriver` / `SecureRandomGlobalIdGenerator` を実装
5. **テスト**: commonTest を実装と同時に追加

## テスト方針

`kidi/kidi-infra/src/commonTest/kotlin/` に配置（kotlin("test")、kmp プラグインが commonTest に自動設定）。

- `HmacPseudonymDeriverTest`
  - **RFC 4231 Test Case 2** の既知ベクトルで導出結果を検証（鍵="Jefe"、メッセージ="what do ya want for nothing?" → `5bdcc146...` → Base64url `W9zBRr9gdU5qBCQmCJV1x1oAPwidJzmDnexYuWTsOEM`）
  - 同一入力で決定的な出力（インスタンスをまたいでも同一）
  - ApplicationId / GlobalId が異なれば出力も異なる（リンク不可性）
  - 出力形式: 43 文字の Base64url
- `SecureRandomGlobalIdGeneratorTest`
  - 生成値の形式: 43 文字の Base64url
  - 一意性: 20 回生成してすべて異なる
  - 生成した GlobalId で HmacPseudonymDeriver による導出が可能（Identity Client フローの結合確認）

検証コマンド: `./gradlew :kidi:kidi-infra:jvmTest`、`./gradlew ktlintFormat ktlintCheck`、`./gradlew :kidi:kidi-infra:build`
