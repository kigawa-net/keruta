# kidi Identity・Credential レジストリのポートとユースケース 実装計画

対応 Issue: Forgejo #7（https://git.kigawa.net/kigawa-net/keruta/issues/7）
全体設計: [doc/domain/kidi-design.md](../domain/kidi-design.md)

## 実装方針

Phase 3（ロードマップ「Credential / Identity レジストリのポートとユースケース（登録・参照・失効）」）として、Identity の登録・参照と Credential の登録・失効の抽象をインフラ非依存のポートとして定義し、ユースケースとテストを追加する。

- 既存の型（Identity / CredentialReference / KidiErr）は変更しない。追加は新規ファイルと KidiErr のエラークラス追加のみ
- ポートは `Res<T, E>` パターン（kicp の `JwksRepository` 等と同様）。永続化はインフラ非依存のため、Phase 8（分散レジストリ）で実装する
- 失効は「失効記録（RevocationRecord）」で表現し、Identity からは CredentialReference を除去する。照会は `IsCredentialRevokedUseCase`（JWT 発行・認証証明検証からの呼び出しを想定）
- テストは Fake リポジトリ（インメモリ）で実装する。永続化のバージョン・競合制御は後続フェーズ

## ファイル・クラス構成

追加するファイル（すべて新規）:

```
kidi/
├── kidi-domain/
│   └── src/commonMain/kotlin/net/kigawa/keruta/kidi/domain/
│       ├── err/KidiErr.kt                    # 追記: IdentityNotFoundErr / CredentialIdInvalidErr /
│       │                                      #        CredentialAlreadyRegisteredErr / CredentialNotFoundErr /
│       │                                      #        CredentialAlreadyRevokedErr
│       ├── identity/IdentityRepository.kt    # save / find ポート
│       └── revocation/
│           ├── RevocationRecord.kt           # credentialId / revokedAtEpochMs / reason
│           └── CredentialRevocationRepository.kt  # revoke / findRevocation ポート
└── kidi-usecase/
    ├── src/commonMain/kotlin/net/kigawa/keruta/kidi/usecase/
    │   ├── identity/
    │   │   ├── RegisterIdentityUseCase.kt    # GlobalIdGenerator + IdentityRepository
    │   │   └── AddCredentialUseCase.kt       # Identity に CredentialReference を追加
    │   └── revocation/
    │       ├── RevokeCredentialUseCase.kt    # 失効記録 + Identity からの除去
    │       └── IsCredentialRevokedUseCase.kt # 失効照会
    └── src/commonTest/kotlin/net/kigawa/keruta/kidi/usecase/
        ├── Fakes.kt                          # FakeIdentityRepository / FakeCredentialRevocationRepository
        ├── identity/RegisterIdentityUseCaseTest.kt
        ├── identity/AddCredentialUseCaseTest.kt
        ├── revocation/RevokeCredentialUseCaseTest.kt
        └── revocation/IsCredentialRevokedUseCaseTest.kt
```

## 実装順序

1. **domain層**: KidiErr にエラー追加 → RevocationRecord → IdentityRepository / CredentialRevocationRepository ポート
2. **usecase層**: RegisterIdentityUseCase → AddCredentialUseCase → RevokeCredentialUseCase → IsCredentialRevokedUseCase
3. **テスト**: Fake + 各ユースケースのテストを実装と同時に追加

## テスト方針

`kidi/kidi-usecase/src/commonTest/kotlin/`（kotlin("test") + kotlinx-coroutines-test、Phase 1 と同構成）。

- `RegisterIdentityUseCaseTest`: 生成した GlobalId + Kind で Identity が登録され、レポジトリから取得できること
- `AddCredentialUseCaseTest`: Credential 追加、複数追加、二重登録拒否、未登録 Identity 拒否、入力バリデーション
- `RevokeCredentialUseCaseTest`: 失効記録の保存・Identity からの除去、失効済み判定、未登録 Credential 拒否、外部失効済み Credential の再失効拒否、入力バリデーション
- `IsCredentialRevokedUseCaseTest`: 失効済み true / 未失効 false / 未知 false / 空入力エラー

検証コマンド: `./gradlew :kidi:kidi-domain:jvmTest :kidi:kidi-usecase:jvmTest`、`./gradlew ktlintFormat ktlintCheck`
