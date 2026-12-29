# kidi 分散合意のコア状態機械 実装計画

対応 Issue: Forgejo #25（https://git.kigawa.net/kigawa-net/keruta/issues/25）
全体設計: [doc/domain/kidi-protocols.md](../domain/kidi-protocols.md) §3、[doc/domain/kidi-design.md](../domain/kidi-design.md) §13

## 実装方針

Phase 8（ロードマップ「P2P ネットワーク・分散合意・事業者/ノード管理」）のうち、
**Phase 8-1 として合意のコアをトランスポート非依存で定義する**（kidi-protocols.md §3-3 の手順 1〜3）。

- 対象: 2 フェーズ（Prepare / Commit）の投票計上、quorum による確定、append-only ログ
- 対象外（後続）: P2P トランスポート実装、view change（leader 切替）、再送・スナップショット同期、確定オペレーションの各レジストリへの適用

### ルール（ConsensusRules、決定的・事業者単位）

| 項目 | 定義 | 根拠 |
|---|---|---|
| leader | active を辞書順に並べ `(sequence - 1) % n` 番目 | kidi-protocols §3-2（ラウンドロービン） |
| quorum | ⌈2n/3⌉ = `(2n + 2) / 3` | n = 3f+1 のとき §3-2 の `2f+1` と一致。kidi-design §3 の 2/3 閾値とも整合 |
| シーケンス | 確定ログの `size + 1`（1 始まり・単一順序） | append-only（§3-3 手順 3） |

### 型・ポート・ユースケース

| 区分 | 名前 | 内容 |
|---|---|---|
| 型 | `ConsensusOperation` | RegisterOperator / RevokeOperator / AddVerifierBinding / RevokeCredential / AdvanceEpoch（§3-1 の管理対象） |
| 型 | `ConsensusMessage` | PrePrepare / Prepare / Commit |
| 型 | `ConsensusState`（committed + pending） / `PendingProposal` / `ConsensusLogEntry` | |
| ポート | `ConsensusStateRepository` | load / save（分散レジストリは後続） |
| ポート | `ConsensusTransport` | broadcast（P2P は後続） |
| ポート | `OperatorRegistry` | active 事業者集合（quorum・leader 判定の基準） |
| ユースケース | `ProposeConsensusOperationUseCase` | leader 検証 → PrePrepare 広送 → 保留提案の保存 |
| ユースケース | `ReceiveConsensusMessageUseCase` | 受信 → 投票計上 → Prepare quorum で Commit 広送 → Commit quorum でログ確定 |

### 実装上の判断

- **広送と保存の順序**: 提案は「広送 → 保存」（広送失敗で状態を変えず再提案可能）。受信処理は「保存 → 広送」（自分の投票を先に確定させる）
- active でない sender のメッセージは拒否（sybil 防止、kidi-design §3）
- 同一送信者の投票は Set で重複排除（冪等）
- quorum 未満では確定しない（safety 優先、kidi-protocols §3-5）

## ファイル・クラス構成

```
kidi/
├── kidi-domain/src/commonMain/.../domain/
│   ├── err/KidiErr.kt                    # 追記: Consensus 系エラー 5 種
│   └── consensus/
│       ├── ConsensusOperation.kt         # sealed + @Serializable（5 オペレーション）
│       ├── ConsensusMessage.kt           # sealed + @Serializable（3 メッセージ）
│       ├── ConsensusLogEntry.kt / PendingProposal.kt / ConsensusState.kt
│       ├── ConsensusRules.kt             # leader / quorum（純関数）
│       └── ConsensusStateRepository.kt / ConsensusTransport.kt / OperatorRegistry.kt
│   └── src/commonTest/.../domain/consensus/ConsensusRulesTest.kt
└── kidi-usecase/
    ├── src/commonMain/.../usecase/consensus/
    │   ├── ProposeConsensusOperationUseCase.kt
    │   └── ReceiveConsensusMessageUseCase.kt
    └── src/commonTest/
        ├── Fakes.kt                     # 追記: FakeConsensusStateRepository / FakeConsensusTransport / FakeOperatorRegistry
        └── consensus/ProposeConsensusOperationTest.kt / ReceiveConsensusMessageTest.kt
```

## テスト方針

- `ConsensusRulesTest` — quorum の値（n=3f+1 で 2f+1 と一致）、leader のラウンドロービン、空集合
- `ProposeConsensusOperationTest` — leader 提案（自分の Prepare 付与 + PrePrepare 広送）、非 leader / 非 active 拒否、重複提案拒否、広送失敗で状態を保存しない、確定済みなら次シーケンス
- `ReceiveConsensusMessageTest` — PrePrepare 受理（Prepare 広送）、非 leader・非 active・不正 sequence 拒否、異オペレーション競合、重複の冪等、Prepare quorum で Commit 広送（未満なら広送しない）、Commit quorum で確定（未満なら確定しない）、重複 Commit の冪等、確定後の次シーケンス受付

検証コマンド: `env JAVA_HOME=/home/kigawa/.config/opencode/opt/jdk-25 LANG=C.utf8 LC_ALL=C.utf8 ./gradlew :kidi:kidi-domain:jvmTest :kidi:kidi-usecase:jvmTest ktlintFormat ktlintCheck`

---

# Phase 8-2: 確定オペレーションのレジストリ適用

対応 Issue: Forgejo #27（https://git.kigawa.net/kigawa-net/keruta/issues/27）

## 実装方針

Phase 8-1 で確定したログを、kidi-protocols.md §3-1 の各レジストリへ反映する。

- **`ApplyConsensusOperationsUseCase`** — 未適用のエントリだけを順番に適用し、
  `ConsensusState.appliedThrough`（ウォーターマーク）を進める
  - **冪等**: 再適用はウォーターマークでスキップ。途中失敗でも水位は進めないため、
    次回は失敗エントリから再開できる（各適用は同一内容なら成功する冪等性）
  - 時刻は `entry.committedAtEpochMs` を使う（どのノードでも同じ結果になる）
- **モデル追加**: `Operator`（kidi-design §2 のレコード: id / publicKey / nodes / capabilities / status）と
  `OperatorStatus`。`RegisterOperator` を ID から**レコード全体**を持つ形に拡張
- **ポート追加・拡張**
  - `VerifierBindingRepository`（save/find、同一内容は冪等・異内容は `VerifierBindingConflictErr`）
  - `EpochStore`（current / advanceTo、後退しない）
  - `OperatorRegistry` に `register` / `revoke` を追加（同一内容は冪等、失効は冪等、未知は `OperatorNotFoundErr`）
- 適用先: RegisterOperator / RevokeOperator → OperatorRegistry、AddVerifierBinding → VerifierBindingRepository、
  RevokeCredential → CredentialRevocationRepository（既失効は成功扱い）、AdvanceEpoch → EpochStore

## テスト方針（ApplyConsensusOperationsTest）

- 4 オペレーションが順次適用されウォーターマークが進む（失効時刻は committedAtEpochMs）
- 適用済みは再適用されない（2 回目は水位でスキップ）
- 未知の事業者失効でエラーになり、後続エントリは適用されない（水位も進まない）
- 部分失敗後、失敗エントリから再開できる（登録済みエントリは冪等）
- 先に失効済み credential の適用は成功する
- 適用完了後は何もしない（保存されない）
- 失効した事業者は active 集合から外れる

検証コマンドは Phase 8-1 と同じ。

---

# Phase 8-3: インメモリトランスポートと4ノード統合テスト

対応 Issue: Forgejo #29（https://git.kigawa.net/kigawa-net/keruta/issues/29）

## 実装方針

Phase 8-1 / 8-2 の合意と適用を、複数ノードの実運用に近い形で検証する。

- **`InMemoryConsensusTransport`**（kidi-infra、ConsensusTransport の初回実装）
  - プロセス内の「ネットワーク」を模す。`broadcast` でキューに取り込み、`drain()` で
    空になるまで全登録ハンドラへ配送（決定的な統合テスト用）
  - 配信先は登録ハンドラ全体（送信者自身を含む）→ 受信側の冪等処理が吸収
  - 実 P2P（TCP 等）は後続フェーズ
- **統合テスト**（kidi-usecase commonTest、test 依存で kidi-infra を利用）
  - 4 事業者ノードが各自の合意状態・レジストリを持ち、共有トランスポートで
    PrePrepare / Prepare / Commit を交換 → 全ノード確定 → 適用まで揃う
  - 1 ノード停止でも quorum（⌈2n/3⌉）で確定できる（フォールトトレランス）
  - leader 交代（sequence 2）で連続確定する

## 統合テストで判明して修正した問題

1. **leader の受理投票が受信側で見えていなかった**: leader は Prepare を広送せず、
   受信側の保留提案が空で初期化されていたため、受信側は quorum（3）に届かない。
   → PrePrepare を受けたノードは **sender（leader）の投票を含めて初期化する**
2. **確定後の古いメッセージでエラーになっていた**: 確定済みシーケンスの Commit を
   受信すると「proposal not found」でエラーとなり、統合テストが止まった。
   → **確定済み（nextSequence より古い）シーケンスのメッセージは無視する**（冪等）

## テスト方針

- `ConsensusMultiNodeIntegrationTest`
  - 4 ノード確定・適用（全ノードで committed / pending クリア / ウォーターマーク / レジストリ反映）
  - 1 ノード（op-d）停止でも quorum で確定、停止ノードは状態を持たない
  - sequence 1（leader op-a）→ sequence 2（leader op-b）の連続確定と適用
- `ReceiveConsensusMessageTest` を新挙動に更新（古い sequence の無視、先取り sequence の拒否）

検証コマンドは Phase 8-1 と同じ（kidi-infra の jvmTest も含む）。

---

# Phase 8-4: view change（leader 切替）

対応 Issue: Forgejo #35（https://git.kigawa.net/kigawa-net/keruta/issues/35）

## 実装方針

leader が停止・応答不能でも、quorum の合意で次の leader に切り替えて合意を継続できるようにする。

- **view** を [ConsensusState] に追加（既定 0）。`ConsensusRules.leader(active, sequence, view)` は
  `sorted[(sequence - 1 + view) % n]` で、view=0 では従来のラウンドロービンと同じ
- **メッセージ**: PrePrepare / Prepare / Commit に `view` を付与（既定 0 で既存互換）。
  新メッセージ `ViewChange(targetView, sequence, senderId)`
- **timeout**: `ConsensusRules.VIEW_CHANGE_TIMEOUT_MS = 30_000`。状態の進行のたびに
  `ConsensusState.lastProgressAtEpochMs` を更新し、経過が timeout 以上なら view change を開始できる
- **`StartViewChangeUseCase`**: timeout 経過を検証 → `ViewChange` を広送 → 自分の投票を記録。
  quorum に達したら view を進め、**保留提案と投票を破棄する**（新 leader が再提案）
- **受信側の扱い**:
  - view が古いメッセージ → 無視（冪等）、view が未来のメッセージ → `ConsensusViewInvalidErr`
  - PrePrepare の leader 検証はメッセージの view で行う
  - ViewChange は active sender・次シーケンス・`targetView == view + 1` のみ受け付け、
    quorum で view を進める
- 対象外（後続）: lagging ノードの状態同期、実 P2P、DKG

## テスト方針

- `ConsensusRulesTest`: view ごとの leader（view=0 で従来と同じ）
- `StartViewChangeUseCaseTest`: timeout 経過で広送＋自票記録、timeout 前はエラー、quorum で view 進行＋破棄、
  非 active 拒否、広送失敗時は状態を保存しない
- `ReceiveConsensusMessageTest`: ViewChange の quorum 進行・未満・重複・古い/飛び越える対象 view、
  未来/古い view の PrePrepare、view1 の新 leader 受理と旧 leader 拒否、lastProgressAt 更新
- `ConsensusMultiNodeIntegrationTest`: **leader（op-a）停止 → 3 事業者が view change → view1 の leader（op-b）が再提案して確定・適用**

検証コマンドは Phase 8-3 と同じ。
