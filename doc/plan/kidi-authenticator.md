# kidi Authenticator層（アプリケーション管理・認証フロー・セッション管理） 実装計画

対応 Issue: Forgejo #11（https://git.kigawa.net/kigawa-net/keruta/issues/11）
全体設計: [doc/domain/kidi-design.md](../domain/kidi-design.md)

## 実装方針

Phase 5（ロードマップ「Authenticator（OIDC / OAuth ゲートウェイ、セッション管理）」）として、kidi-design.md §3 の Authenticator 層のうち「アプリケーション管理」「認証要求の受付」「認証フローの制御」「セッション管理」「JWT の受け渡し」をインフラ非依存で実装する。

- **制約の反映**（§3）:
  - 「JWT を発行できない」→ `CompleteAuthenticationUseCase` / `RedeemAuthorizationCodeUseCase` は Verifier Network から受け取った `SignedJwt` を格納・転送するだけ
  - 「認証情報を保持しない」「Global ID を取得しない」→ 本層の入出力に認証情報・GlobalId は存在しない
  - 「単独で認証を確定できない」→ セッションは PENDING（認証待ち）から始め、外部の認証完了を受けたときにだけ COMPLETED になる
- フロー（OAuth のアーケネーションコードフローに相当）:
  1. `RegisterApplicationUseCase` — アプリ登録（applicationId / name / redirectUris）
  2. `StartAuthenticationUseCase` — 認証要求を検証（登録アプリ・redirect_uri ホワイトリスト）して PENDING セッション作成
  3. `CompleteAuthenticationUseCase` — Verifier Network から JWT を受け取り COMPLETED に遷移、1回限りの認可コードを発行
  4. `RedeemAuthorizationCodeUseCase` — コードを JWT に交換（1回限り・交換後にセッション削除でリプレイ防止）
- 既存の型への変更は `SignedJwt` への `@Serializable` 追加のみ（AuthSession の永続化対応）。新規モジュール・新規依存なし

## ファイル・クラス構成

追加するファイル（すべて新規）:

```
kidi/
├── kidi-domain/
│   └── src/commonMain/kotlin/net/kigawa/keruta/kidi/domain/
│       ├── err/KidiErr.kt                    # 追記: Application 系 5 / AuthRequestInvalid / SessionIdInvalid /
│       │                                      #        AuthorizationCodeInvalid / AuthSession 系 4
│       ├── application/
│       │   ├── Application.kt                # applicationId / name / redirectUris
│       │   └── ApplicationRepository.kt      # save / find ポート
│       └── session/
│           ├── AuthSession.kt                # セッション本体（状態・期限・認可コード・JWT）
│           ├── AuthSessionStatus.kt          # PENDING / COMPLETED
│           ├── AuthSessionRepository.kt      # save / find / findByAuthorizationCode / delete
│           ├── SessionIdGenerator.kt         # ポート
│           └── AuthorizationCodeGenerator.kt # ポート（1回限りの高エントロピー値）
└── kidi-usecase/
    ├── src/commonMain/kotlin/net/kigawa/keruta/kidi/usecase/
    │   ├── application/RegisterApplicationUseCase.kt
    │   └── authenticator/
    │       ├── StartAuthenticationUseCase.kt
    │       ├── CompleteAuthenticationUseCase.kt
    │       └── RedeemAuthorizationCodeUseCase.kt
    └── src/commonTest/kotlin/net/kigawa/keruta/kidi/usecase/
        ├── Fakes.kt                          # 追記: FakeApplicationRepository / FakeAuthSessionRepository /
        │                                      #        FakeSessionIdGenerator / FakeAuthorizationCodeGenerator
        ├── application/RegisterApplicationUseCaseTest.kt
        └── authenticator/
            ├── StartAuthenticationUseCaseTest.kt
            ├── CompleteAuthenticationUseCaseTest.kt
            └── RedeemAuthorizationCodeUseCaseTest.kt
```

## 実装順序

1. **domain層**: Application / ApplicationRepository → AuthSession 系 → Generator ポート → KidiErr 追記
2. **usecase層**: RegisterApplication → StartAuthentication → CompleteAuthentication → RedeemAuthorizationCode
3. **テスト**: Fake と各ユースケースのテストを実装と同時に追加

## テスト方針

- `RegisterApplicationUseCaseTest`: 登録、二重登録拒否、入力バリデーション（空 appId / 空 name / 空 redirectUris）
- `StartAuthenticationUseCaseTest`: PENDING セッション作成（sessionId・期限・state 保持）、未登録アプリ拒否、未登録 redirect_uri 拒否、入力バリデーション
- `CompleteAuthenticationUseCaseTest`: COMPLETED への遷移と JWT・認可コード格納、未存在 / 期限切れ / 非 PENDING 拒否、空 sessionId
- `RedeemAuthorizationCodeUseCaseTest`: コード → JWT 交換、交換後の消費（2回目拒否）、未知コード / PENDING / 期限切れ / 空コードの拒否

検証コマンド: `./gradlew :kidi:kidi-domain:jvmTest :kidi:kidi-usecase:jvmTest`、`./gradlew ktlintFormat ktlintCheck`
