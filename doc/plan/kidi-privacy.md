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

---

# Phase 7-2: 匿名資格情報のブラインド発行フロー

対応 Issue: Forgejo #33（https://git.kigawa.net/kigawa-net/keruta/issues/33）

## 実装方針

Phase 7-1 の提示フローに対する、匿名資格情報の発行（ブラインド発行）の 2 往復フローを
暗号方式から独立して定義する（kidi-privacy.md §3-3）。

- 対象: 発行要求生成（端末）・ブラインド署名（発行側）・アンブラインド（端末）
- 対象外（後続）: ブラインド署名等の暗号実装、発行要求と認証証跡の連携、述語 ZKP、失効アキュムレータ

### 設計上の制約

- `CredentialIssuanceRequest` に端末の秘密（credentialSecret）・属性の値を含めない
- `CredentialIssuanceState`（秘密・主張・blindingSecret）は端末のみ保持し、発行側へ送らない
- 発行側は要求エポックが現エポック（`EpochStore`）に一致する場合だけ署名する
- 応答は要求 ID・エポックと対応し、署名が空でないことを発行側・端末側の両方で確認する
- アンブラインド結果の秘密・エポック・主張が途中状態と一致しなければ受け付けない

### モデル・ポート（domain 層）

| 種別 | 名前 | 内容 |
|---|---|---|
| モデル | `CredentialIssuanceId` / `CredentialIssuanceRequest` | 要求 ID・ブラインドコミットメント・主張名・エポック |
| モデル | `CredentialIssuanceState` | 端末のみ保持（credential / request / blindingSecret） |
| モデル | `CredentialIssuanceResponse` | 要求 ID・ブラインド署名・エポック |
| ポート | `AnonymousCredentialBlinder` | 端末側: blind / unblind |
| ポート | `AnonymousCredentialIssuer` | 発行側: issue |
| ポート | `CredentialIssuanceIdGenerator` | 1 回限りの要求 ID 生成 |

### ユースケース（usecase 層）

- `StartCredentialIssuanceUseCase` — 資格情報の事前検証 → 要求 ID 生成 → blind → 要求と途中状態の整合確認
- `IssueAnonymousCredentialUseCase` — 要求検証 → 現エポック確認 → issuer.issue → 応答の整合確認
- `CompleteCredentialIssuanceUseCase` — 途中状態検証 → 応答の整合確認 → unblind → 確定資格情報の整合確認

## ファイル・クラス構成

```
kidi/
├── kidi-domain/src/commonMain/.../domain/
│   ├── err/KidiErr.kt                         # 追記: 発行系エラー 4 種
│   └── privacy/
│       ├── CredentialIssuanceId.kt
│       ├── CredentialIssuanceRequest.kt
│       ├── CredentialIssuanceState.kt
│       ├── CredentialIssuanceResponse.kt
│       ├── AnonymousCredentialBlinder.kt
│       ├── AnonymousCredentialIssuer.kt
│       └── CredentialIssuanceIdGenerator.kt
│   └── src/commonTest/.../domain/privacy/PrivacyModelTest.kt   # 追記
└── kidi-usecase/
    ├── src/commonMain/.../usecase/privacy/
    │   ├── StartCredentialIssuanceUseCase.kt
    │   ├── IssueAnonymousCredentialUseCase.kt
    │   └── CompleteCredentialIssuanceUseCase.kt
    └── src/commonTest/
        ├── Fakes.kt                           # 追記: Fake 3 種
        └── privacy/StartCredentialIssuanceUseCaseTest.kt /
                    IssueAnonymousCredentialUseCaseTest.kt /
                    CompleteCredentialIssuanceUseCaseTest.kt
```

## テスト方針

- `PrivacyModelTest` — 要求の JSON に秘密・属性値が含まれないこと、各モデルの往復変換
- `StartCredentialIssuanceUseCaseTest` — 要求に秘密・属性値が含まれず途中状態に資格情報が残ること、
  空の秘密・空/重複主張・空要求 ID・ブラインド失敗・不整合な途中状態の拒否
- `IssueAnonymousCredentialUseCaseTest` — 現エポック要求への応答、空要求・古い/先のエポックの拒否、
  issuer 失敗、応答の不一致拒否
- `CompleteCredentialIssuanceUseCaseTest` — 対応応答での確定、応答/途中状態の不一致拒否、
  unblind 失敗・結果不一致の拒否、開始→発行→完了の 2 往復フロー

検証コマンド: `env JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 LANG=C.utf8 LC_ALL=C.utf8 ./gradlew -Dorg.gradle.jvmargs="-Xmx2048m -Dfile.encoding=UTF-8 -XX:TieredStopAtLevel=1" ktlintFormat ktlintCheck :kidi:kidi-domain:jvmTest :kidi:kidi-usecase:jvmTest`

---

# Phase 7-3: 選択的属性開示の述語開示（predicate disclosure）

対応 Issue: Forgejo #37（https://git.kigawa.net/kigawa-net/keruta/issues/37）

## 実装方針

選択的属性開示に述語開示を追加する。属性の値を明かさずに「条件を満たすこと」だけを
要求・証明できるようにする（kidi-privacy.md §5）。

- 対象: 述語の要求モデル（`ClaimPredicate` / `PredicateOperator`）、チャレンジ発行時の検証、
  提示生成時の端末側充足判定、検証結果への述語名記録
- 対象外（後続）: 述語を zero-knowledge に証明する proof の暗号実装（proof ポートの実装側の責務）

### 設計上の制約

- 述語要求に含むのは主張名・演算子・条件値（しきい値や集合）。ユーザーの属性値は含めない
- EQUALS は値 1 個、IN_SET は 1 個以上、GREATER_THAN_OR_EQUAL / LESS_THAN_OR_EQUAL は
  数値 1 個。整形式でない述語・同一主張名×同一演算子の重複は拒否する
- 端末は提示の生成前に主張が述語を満たすかを判定し、満たさない・主張が無い・値が数値で
  ない場合は提示を生成しない（proof の生成を試みない）
- 検証結果 `VerifiedAnonymousProof` には満たした述語の主張名だけを記録し、条件値や
  属性値は含めない

### モデル（domain 層）

| 種別 | 名前 | 内容 |
|---|---|---|
| 列挙 | `PredicateOperator` | EQUALS / IN_SET / GREATER_THAN_OR_EQUAL / LESS_THAN_OR_EQUAL |
| モデル | `ClaimPredicate` | 主張名・演算子・条件値 |
| 拡張関数 | `isWellFormed()` / `isSatisfiedBy()` | 整形式判定・端末側の充足判定 |
| 追記 | `DisclosureRequest.predicates` / `VerifiedAnonymousProof.satisfiedPredicates` | 述語要求と充足記録 |
| エラー | `PresentationPredicateInvalidErr` / `PresentationPredicateUnsatisfiedErr` | 不正な述語 / 未充足 |

### ユースケースの変更

- `StartPresentationChallengeUseCase` — 述語の整形式・重複検証を追加
- `CreateAnonymousPresentationUseCase` — 要求述語の整形式確認と充足判定を追加（未充足なら生成しない）
- `VerifyAnonymousPresentationUseCase` — 検証結果に `satisfiedPredicates` を記録

## テスト方針

- `ClaimPredicateTest`（新規）— 各演算子の充足/不充足・整形式判定
- `PrivacyModelTest` — 述語の JSON 契約、検証結果への述語名記録（値を含まない）
- `StartPresentationChallengeUseCaseTest` — 述語付きチャレンジ、重複・整形式でない述語の拒否
- `CreateAnonymousPresentationUseCaseTest` — 述語充足で値を開示せずに生成、未充足・不正述語で生成しない
- `VerifyAnonymousPresentationUseCaseTest` — 検証結果への述語名記録と値の非含有

検証コマンド: `env JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 LANG=C.utf8 LC_ALL=C.utf8 ./gradlew -Dorg.gradle.jvmargs="-Xmx2048m -Dfile.encoding=UTF-8 -XX:TieredStopAtLevel=1" ktlintFormat ktlintCheck :kidi:kidi-domain:jvmTest :kidi:kidi-usecase:jvmTest`

---

# Phase 7-4: 失効アキュムレータと witness の提示検証統合

対応 Issue: Forgejo #39（https://git.kigawa.net/kigawa-net/keruta/issues/39）

## 実装方針

credentialId を明かさずに「提示する資格情報が失効していない」ことを証明できるよう、
失効アキュムレータのモデル・更新・witness 発行と、提示生成・検証・合意適用への統合を
暗号方式から独立して定義する（kidi-privacy.md §6）。

- 対象: アキュムレータ更新（冪等）、witness 生成、提示生成/検証への統合、合意適用での更新
- 対象外（後続）: 累積値計算・非会員証明の暗号実装、witness の更新配布プロトコル

### 設計上の制約

- `RevocationAccumulator` は公開状態（epoch / version / value）のみで、個々の credentialId を含まない
- `RevocationWitness` は端末のみ保持（epoch / version / value）。credential の秘密を含まない
- アキュムレータの追加は冪等（同じ credentialId の再追加は同じ状態を返す）
- 提示生成は現エポックの witness を要求し、エポック不一致・空・負の版を拒否
- 提示検証は現時点のアキュムレータを必須とし（無い・不整合は拒否）、proof 検証へ渡す。
  検証結果にはアキュムレータの版だけを記録する
- `ApplyConsensusOperationsUseCase` は `RevokeCredential` 適用時に失効レジストリと同じエポックの
  アキュムレータを更新する

### モデル・ポート（domain 層）

| 種別 | 名前 | 内容 |
|---|---|---|
| モデル | `RevocationAccumulator` | エポック・版・累積値（公開状態） |
| モデル | `RevocationWitness` | エポック・版・witness 値（端末保持） |
| ポート | `RevocationAccumulatorRepository` | findCurrent / save |
| ポート | `RevocationAccumulatorUpdater` | initial / add（add は冪等） |
| ポート | `RevocationWitnessProvider` | witness(accumulator, credential) |
| 変更 | `AnonymousProofGenerator` / `AnonymousProofVerifier` | witness / accumulator 引数を追加 |
| 変更 | `VerifiedAnonymousProof` | `revocationVersion` を追加 |
| エラー | `RevocationAccumulatorInvalidErr` / `RevocationAccumulatorNotFoundErr` / `RevocationAccumulatorUpdateErr` / `RevocationWitnessInvalidErr` / `RevocationWitnessGenerationErr` | |

### ユースケース

- 新規 `UpdateRevocationAccumulatorUseCase` — 初期化・冪等追加・版の整合確認・保存
- 新規 `CreateRevocationWitnessUseCase` — 最新アキュムレータ取得 → witness 生成 → 整合確認
- 変更 `CreateAnonymousPresentationUseCase` — witness 検証と proof 生成器への伝播
- 変更 `VerifyAnonymousPresentationUseCase` — 現アキュムレータ取得・検証・版の記録
- 変更 `ApplyConsensusOperationsUseCase` — `RevokeCredential` 適用時のアキュムレータ更新

## テスト方針

- `UpdateRevocationAccumulatorUseCaseTest` — 初期化・版の加算・再追加の冪等性・入力/更新結果/保存状態の不整合拒否
- `CreateRevocationWitnessUseCaseTest` — witness 生成と秘密の非含有、アキュムレータ不在・不整合、生成結果の不整合拒否
- `CreateAnonymousPresentationUseCaseTest` — witness のエポック・値・版の拒否、生成器への伝播
- `VerifyAnonymousPresentationUseCaseTest` — 現アキュムレータの取得・不整合拒否、検証器への伝播、版の記録
- `ApplyConsensusOperationsTest` — 失効オペレーション適用でアキュムレータが更新されること
- `PrivacyModelTest` — アキュムレータ・witness・検証結果の JSON 契約

検証コマンド: `env JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 LANG=C.utf8 LC_ALL=C.utf8 ./gradlew -Dorg.gradle.jvmargs="-Xmx2048m -Dfile.encoding=UTF-8 -XX:TieredStopAtLevel=1" ktlintFormat ktlintCheck :kidi:kidi-domain:jvmTest :kidi:kidi-usecase:jvmTest`
