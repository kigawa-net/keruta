# kidi Identityモデル・仮名ID導出 実装計画

対応 Issue: #734 / 全体設計: [doc/domain/kidi-design.md](../domain/kidi-design.md)

## 実装方針

分散型ID基盤（kidi）の最初の実装スライスとして、ID モデルとサービス固有仮名ID（Service-scoped ID）の導出を、自己完結してテスト可能な形で実装する。

- 新規 KMP モジュールグループ `kidi`（`:kidi:kidi-domain` / `:kidi:kidi-usecase`、JVM + JS 対応）を追加する
- 既存モジュール（kicp 等）のパターンに従う: `Res<T, E>` によるエラーハンドリング、手動 Factory、例外を使わないユースケース、ワイルドカードインポート禁止
- 仮名IDの導出は `ServiceScopedId = PseudonymDeriver(GlobalId, ApplicationId)` として行う。想定実装は `HMAC-SHA256(鍵=GlobalId, メッセージ=ApplicationId)` だが、**鍵素材を扱う HMAC 実装は本計画に含めない**（Phase 2 で infra 層として実装）
- Global ID の保持と導出を行うのは **Identity Client**（ユーザー端末上のコンポーネント）。Authenticator は Global ID を取得しない（kidi-design.md §3/§5 の制約）
- 本計画ではドメイン層にポート `PseudonymDeriver` を定義し、usecase はポートにのみ依存する。テストは Fake 実装で行う
- ID 型（GlobalId / ServiceScopedId / SessionId / ApplicationId）は kicp の `IdentityId` と同様の値オブジェクト（@Serializable な data class）とする
- `Identity` は GlobalId + IdentityKind + CredentialReference のリストで構成する。秘密情報（パスワード、秘密鍵等）は保持しない。Memberships / Permission Bindings は Phase 3 以降で追加する

## ファイル・クラス構成

追加するファイル一覧（すべて新規）:

```
kidi/
├── kidi-domain/
│   ├── build.gradle.kts
│   └── src/commonMain/kotlin/net/kigawa/keruta/kidi/domain/
│       ├── err/
│       │   └── KidiErr.kt                      # 基底 + GlobalIdInvalidErr + ApplicationIdInvalidErr
│       ├── identity/
│       │   ├── GlobalId.kt                     # ネットワーク全体の識別子
│       │   ├── ServiceScopedId.kt              # アプリケーション単位の仮名ID
│       │   ├── SessionId.kt                    # セッション単位の識別子
│       │   ├── IdentityKind.kt                 # USER / ORGANIZATION / SERVICE / AGENT / DEVICE / NODE
│       │   └── Identity.kt                     # GlobalId + kind + credentials
│       ├── credential/
│       │   ├── CredentialKind.kt               # EMAIL / OTP / PASSKEY / PUBLIC_KEY / EXTERNAL
│       │   └── CredentialReference.kt          # 認証情報の参照（秘密情報は含まない）
│       ├── application/
│       │   └── ApplicationId.kt                # 仮名IDの導出先アプリケーション識別子
│       └── pseudonym/
│           └── PseudonymDeriver.kt             # ポート: derive(GlobalId, ApplicationId): ServiceScopedId
└── kidi-usecase/
    ├── build.gradle.kts
    └── src/commonMain/kotlin/net/kigawa/keruta/kidi/usecase/
        └── pseudonym/
            ├── DeriveServiceScopedIdInput.kt
            └── DeriveServiceScopedIdUseCase.kt # インターフェース + DeriveServiceScopedIdUseCaseImpl

変更するファイル:
- settings.gradle.kts          # kidi モジュールの includeDsl 登録
- doc/README.md                # domain 一覧・モジュール一覧に kidi を追加
- doc/domain/glossary.md       # kidi 関係の用語を追加
```

## 実装順序

1. **settings.gradle.kts**: `includeDsl { includeIfExistsAndGroup("kidi") { includeIfExists("domain"); includeIfExists("usecase") } }` を追加
2. **build.gradle.kts**: kicp と同テンプレート（`id("kmp")`, `id("serialize")`, `api(project(":kodel:api"))`）。usecase は `api(project(":kidi:kidi-domain"))` を追加
3. **domain層**: ID 型（GlobalId / ServiceScopedId / SessionId / ApplicationId）→ IdentityKind / CredentialKind / CredentialReference / Identity → KidiErr → PseudonymDeriver ポートの順に実装
4. **usecase層**: DeriveServiceScopedIdUseCase（インターフェース + Impl）。Impl は入力検証（GlobalId / ApplicationId が空でないこと）を行い、不正なら `Res.Err` を返す。検証通過後、PseudonymDeriver に委譲する
5. **テスト**: domain・usecase の commonTest を実装と同時に追加する

## テスト方針

KMP モジュールのため `src/commonTest/kotlin/` に配置し、kotlin("test") と kotlinx-coroutines-test を使用する（`kodel/api` の EntrypointTest と同スタイル）。

- `DeriveServiceScopedIdUseCaseTest`（Fake PseudonymDeriver を使用）
  - 同一の GlobalId + ApplicationId に対して常に同じ ServiceScopedId が返る（決定性）
  - ApplicationId が異なれば異なる ServiceScopedId が返る（アプリ間リンク不可性）
  - GlobalId が異なれば異なる ServiceScopedId が返る
  - 空の GlobalId / ApplicationId に対して `Res.Err`（GlobalIdInvalidErr / ApplicationIdInvalidErr）が返る
  - Fake deriver に GlobalId と ApplicationId がそのまま渡ることを確認（鍵素材の受け渡し検証）
- `IdentityTest`
  - Credential の追加・変更を行っても GlobalId は不変であること（data class の copy 意味論）
  - IdentityKind / CredentialKind の値集合が設計どおりであること

検証コマンド: `./gradlew :kidi:kidi-domain:test :kidi:kidi-usecase:test`、`./gradlew ktlintFormat ktlintCheck`、`./gradlew :kidi:kidi-usecase:build`
