# kidi プライバシー — 匿名認証証明・選択的属性開示

> **ステータス**: 設計案（2026-12 時点）
>
> [kidi-design.md](kidi-design.md) の §9（認証フロー）・§11（兼任条件）・§12（プライバシーモデル）、
> [kidi-protocols.md](kidi-protocols.md) の §2-5（相関とプライバシー）、
> [kidi-identity-lifecycle.md](kidi-identity-lifecycle.md) の §7（検証項目）を前提とする具体化。

---

## 1. スコープ

この文書は kidi-design.md §18 の未確定項目「匿名認証証明プロトコル」を規定し、
Phase 7（privacy）のうち次を扱う。

- 匿名資格情報（Anonymous Credential）と匿名認証証明（提示）
- ゼロ知識証明（ZKP）による所有・有効性の証明
- 選択的属性開示（要求された主張だけを開示する）
- 述語開示（値を明かさず条件を満たすことの証明要求。Phase 7-3）
- 匿名資格情報のブラインド発行フロー（Phase 7-2）
- 失効アキュムレータと非会員 witness（Phase 7-4）

対象外（後続）:

- 暗号方式（BBS+ / CL 署名 / 盲署名 + OR 証明 等）の選定と実装（Phase 7-5 以降）
- 述語 ZKP の proof の具体構成（範囲証明・所属証明等。Phase 7-5 以降）
- 失効アキュムレータの暗号実装・witness の更新配布（Phase 7-5 以降）
- 匿名通信・通信ログの最小化（Phase 8 のnetworkと併せて）
- DKG・エポック鍵（JWKS の `kid`）との具体的な結び付け（Phase 8）

共通の前提（kidi-design.md）:

| 前提 | 出典 |
|---|---|
| どの層も永続状態に保持してよいのは認証の識別子と公開検証材料のみ | §12 |
| Verifier は属性値を保持せず、属性から導出される credentialId だけで認証に対応する | §6・§12 |
| JWT に Global ID・個人情報を含めない | §10 |
| 認証と JWT 発行を結び付けにくくする（認証と発行の担当を分ける） | §9 |
| 同じ事業者が Client と Verifier を兼任しても両側の情報を結び付けられない | §11「兼任条件」 |

---

## 2. 目標と脅威モデル

### 2-1. 守るもの（結び付け不可能性）

| 対象 | 攻撃者 | 目標 |
|---|---|---|
| 認証（Verifier が知る credentialId）と JWT 発行要求（`sub` / `aud` / `jti`） | Verifier・署名者・Client 事業者 | 同一の認証に由来することを結び付けられない |
| 同一ユーザーの複数回の提示 | 検証者・署名者・観測者 | 同じ匿名資格情報から作られた提示同士を結び付けられない |
| 複数アプリケーションでの利用 | アプリケーション・Client・署名者 | 同じユーザーであることを ServiceScopedId 以外から結び付けられない |
| 開示しなかった属性 | 検証者・署名者 | 要求されていない属性の値を知らない |

- 事業者間の共謀（全ノードが結託した場合の一意な対応付け）への耐性は暗号方式の選定と
  匿名通信と併せて検証する（本節の目標はプロトコル上の構造で満たす範囲を示す）。
- 通信タイミング・パケットサイズ等の相関は匿名通信（Phase 8）で緩和する。

### 2-2. 守らないもの（前提）

- GlobalId と ServiceScopedId の導出関係（GlobalId は端末のみが保持する。kidi-design.md §7）
- ユーザーが自ら開示した主張（提示に含まれる属性値は検証者に見える）
- 事業者による閾値署名自体の安全性（kidi-protocols.md §2）
- JWT の有効期間内の再利用（kidi-design.md §10）

### 2-3. 攻撃

| 攻撃 | 対策 |
|---|---|
| 提示のリプレイ | 1 回限りの提示チャレンジに束縛。成功で消費。期限切れは拒否 |
| 別リクエストへの転用 | チャレンジに `aud` と要求ダイジェスト（unsigned JWT の正規化ハッシュ）を束縛 |
| 失効済み credential の提示 | 現エポックの検証材料と失効状態で検証。期限切れエポック・失効済みは拒否 |
| 要求外の属性開示 | 要求された主張名のみ開示。検証側で過不足・重複を拒否 |
| 識別子による相関 | 提示・検証結果に credentialId / GlobalId / 安定仮名を含めない（§4） |

---

## 3. 匿名資格情報

### 3-1. モデル

認証成功後に Verifier Network がユーザー端末へ発行する匿名資格情報。
**端末（Identity Client）のみが保持する**。ネットワーク側は公開検証材料のみを保持する。

```
AnonymousCredential（端末のみ保持）
  credentialSecret: # 所有証明の秘密（端末から出ない）
  epoch:            # 発行時のエポック
  claims:           # 検証済みの主張（name / value）。端末のみ保持
```

- 資格情報は **エポック** に紐付く（kidi-protocols.md §2-2）。エポックが進むと再発行が必要。
- `claims` は「電子メール検証済み」等の **検証で確認済みの主張** に限る。
  メールアドレス等の生の属性値をネットワークが永続保持することはない（kidi-design.md §12）。
- 発行はブラインド署名を前提とする（発行側は提示に使う秘密や属性値を学習しない）。
  具体的な暗号方式は Phase 7-3 以降で確定する。

### 3-2. 所有と有効性

提示は ZKP で次を示す（暗号処理はポートに隔離する）。

1. 発行された匿名資格情報の秘密を所有している
2. 現エポックで有効であり、失効していない
3. 要求された主張を満たしている（開示または述語証明）

検証者は資格情報そのものや credentialId を見ない。受け取るのは `AnonymousPresentation` のみ。

### 3-3. 発行フロー（ブラインド発行、Phase 7-2）

認証完了後、端末と発行側（Verifier Network）は 2 往復で匿名資格情報を発行する。
端末の秘密と主張の値は端末から出ず、発行側はブラインド署名だけを行う。

```
CredentialIssuanceRequest（端末 → 発行側）
  requestId:           # 1 回限りの要求識別子
  blindedCommitment:   # 資格情報の内容を隠したコミットメント
  claimNames:          # 発行を要求する主張名（値は含まない）
  epoch:               # 要求するエポック

CredentialIssuanceState（端末のみ保持、発行側へ送らない）
  credential:          # 確定前の資格情報（秘密・主張）
  request:             # 送った要求
  blindingSecret:      # アンブラインドに使う端末側の秘密

CredentialIssuanceResponse（発行側 → 端末）
  requestId:           # 対応する要求 ID
  blindSignature:      # ブラインド署名
  epoch:               # 発行したエポック
```

1. **要求生成（端末）**: 資格情報の秘密・主張が空でなく主張名が重複しないことを確認し、
   新しい `requestId` でブラインド要求と途中状態を生成する。要求には秘密も主張の値も
   含めない（`claimNames` は値ではなく主張名のみ）。
2. **発行（発行側）**: 要求の識別子・コミットメント・主張名を検証し、要求エポックが
   現エポック（`EpochStore.current()`）に一致する場合だけブラインド署名する。
   応答は要求 ID・エポックと対応し、署名が空でないことを確認して返す。
   古い・先のエポックの要求には署名しない（失効済み資格情報の再発行を防ぐ）。
3. **確定（端末）**: 応答の要求 ID・エポック・署名を検証し、`unblind` で資格情報を確定する。
   確定結果の秘密・エポック・主張は途中状態と一致しなければ受け付けない。

- ブラインド署名により、発行側は発行した資格情報と後続の提示を結び付けられない（§2-1）。
- 暗号処理（ブラインド化・ブラインド署名・アンブラインド）は
  `AnonymousCredentialBlinder` / `AnonymousCredentialIssuer` ポートに隔離し、
  Phase 7-2 ではモデル・ポート・ユースケースのみを定義する。

---

## 4. 提示（Presentation）の構造と相関排除

### 4-1. メッセージ

```
PresentationChallenge（調整ノードが毎回新規発行・揮発保持）
  presentationId:  # 1 回限りの識別子
  nonce:           # 使い捨て乱数
  context: { audience, requestDigest }  # 対象アプリと JWT 要求への束縛
  disclosureRequest: { claimNames }     # 要求する主張名の集合
  epoch:           # 現エポック
  expiresAtEpochMs

AnonymousPresentation（端末が生成）
  presentationId
  epoch
  proof            # チャレンジに束縛された ZKP
  disclosedClaims  # 要求された主張のみ（name / value）

VerifiedAnonymousProof（検証結果）
  presentationId
  epoch
  disclosedClaimNames  # 主張名のみ。値は残さない
  verifiedAtEpochMs
```

### 4-2. 禁止フィールド

`AnonymousPresentation` 及び `VerifiedAnonymousProof` に次を含めてはならない。

- `credentialId`（Verifier の認証ログと結び付く）
- `globalId` / 安定した仮名
- 開示要求にない属性値・属性名
- 高分解能のタイムスタンプ等、提示間で照合できる値

含めてよいのは `presentationId`（1 回限り）、`epoch`、`proof`、要求された `disclosedClaims` だけである。
構造的な検査をドメインのテスト（JSON 契約）で行う。

### 4-3. フロー

1. **提示チャレンジ発行**: 調整ノード（署名者と別でもよい）が、正規化した unsigned JWT 要求
   から `context` を作り、`PresentationChallenge` を発行して揮発的に保持する（1 回限り・期限付き）。
2. **提示生成**: 端末が匿名資格情報とチャレンジから `AnonymousPresentation` を生成する。
   開示するのは要求された主張だけ。
3. **提示検証**: 署名者・検証者は現エポックの公開検証材料で `proof` を検証する。
   成功したらチャレンジを消費し、`VerifiedAnonymousProof` を返す。
4. **JWT 発行**: `VerifiedAnonymousProof` を kidi-protocols.md §2-3 ② の
   「認証証明が検証済みであることの証跡」として使う。JWT のクレームには元から属性値も
   credentialId も含めない（kidi-design.md §10）。

- 認証（Verifier）と提示の検証・JWT 発行を担当するノードは分ける（kidi-design.md §9）。
- 兼任事業者にも同じ構造が適用される。提示には Client 側の ServiceScopedId も
  Verifier 側の credentialId も現れないため、兼任事業者は両側の情報を提示から結び付けられない
  （kidi-design.md §11「兼任条件」）。

---

## 5. 選択的属性開示

- `DisclosureRequest.claimNames` は検証に必要な最小の主張名集合を指定する。
- 端末は要求された主張名に一致するものだけを `disclosedClaims` に含める。
  要求にない主張を余分に開示してはならない。
- 検証側は、開示された主張名が要求と過不足なく一致し、重複・空の主張がないことを確認する。
- 主張の値は検証の間だけ扱い、`VerifiedAnonymousProof` には主張名だけを残す。
  永続ログ（監査が必要な場合）にも値は残さない（kidi-design.md §12）。
- **述語開示**（Phase 7-3）: `DisclosureRequest.predicates` で「18 歳以上」等の条件を
  演算子（EQUALS / IN_SET / GREATER_THAN_OR_EQUAL / LESS_THAN_OR_EQUAL）と条件値で指定する。
  端末は値を開示せず、proof に条件を満たすことの証明を含める。
  条件値（しきい値・集合）は要求者の方針でありユーザーの属性ではないため、要求に含めてよい。
  端末側のユースケースは提示の生成前に主張が述語を満たすかを判定し、満たさない場合は
  提示を生成しない（proof の生成を試みない）。検証結果には満たした述語の主張名だけを残す。
  述語を zero-knowledge に証明する proof の具体構成は proof ポートの実装側の責務
  （Phase 7-4 以降）。
- JWT には既定で属性を含めない（kidi-design.md §10）。属性をアプリへ渡す必要がある場合は、
  JWT ではなくアプリ側の別手続きとする（未確定事項、§8）。

---

## 6. 失効とエポック

- 匿名提示の検証は **現エポック** の公開検証材料で行う。チャレンジ・提示のエポックが
  現エポックと一致しない場合は拒否する（再発行が必要）。
- 失効済み credential の提示は拒否する。失効の反映は合意ログ確定後の発行・検証要求から行う
  （kidi-identity-lifecycle.md §6-2）。

### 失効アキュムレータと witness（Phase 7-4）

失効状態を credentialId を明かさずに証明するため、エポックごとの **失効アキュムレータ**
（累積値）と、端末が保持する **非会員 witness** を使う。

```
RevocationAccumulator（公開状態。個々の credentialId は含めない）
  epoch:   # エポック
  version: # 更新の版（初期 0、失効の追加ごとに +1）
  value:   # 累積値（公開検証材料）

RevocationWitness（端末のみ保持）
  epoch:   # 対応するアキュムレータのエポック
  version: # 対応するアキュムレータの版
  value:   # 非会員 witness の値
```

1. **更新**: 失効（合意で確定した `RevokeCredential` の適用や失効手続き）のたびに、
   現エポックのアキュムレータへ credentialId を追加する。アキュムレータが未作成の
   エポックでは初期状態（版 0）を作ってから追加する。
   同じ credentialId の再追加は **冪等**（同じ累積値・版を返す）とし、合意適用の
   再試行で状態が変わらないようにする。
2. **witness 生成（端末）**: 端末は現エポックの最新アキュムレータから、保持する
   匿名資格情報の非会員 witness を生成する。witness はアキュムレータのエポック・版と
   一致し、資格情報のエポックと一致する必要がある。credential の秘密は端末から出ない。
3. **提示生成**: 現版の witness を proof 生成に渡す。witness が空・負の版・
   チャレンジとエポック不一致の場合は提示を生成しない。
4. **提示検証**: 検証者は現時点の最新アキュムレータを取得する（無い・不整合なら拒否）。
   proof 検証へアキュムレータを渡し、失効済み credential の提示や古い witness による
   提示は検証失敗する。検証結果には確認に使ったアキュムレータの版だけを記録し、
   witness や累積値の詳細は残さない。

- 暗号処理（累積値の計算・非会員証明）は `RevocationAccumulatorUpdater` /
  `RevocationWitnessProvider` / `AnonymousProofGenerator` / `AnonymousProofVerifier`
  ポートに隔離し、Phase 7-4 ではモデル・更新フロー・ユースケース・テスト統合のみを定義する。
- 確定した失効の適用（`ApplyConsensusOperationsUseCase`）は失効レジストリへの記録と
  同じエポックのアキュムレータ更新を冪等に行う。

- 復旧・失効ログと Identity の結び付き（kidi-identity-lifecycle.md §7）は、
  ログに識別子のみを残すこと（§12）と提示への相関排除で緩和する。残存リスクは匿名通信と
  合わせて検証する。

---

## 7. 実装方針（Phase 7-1）

- ドメインモデル（`net.kigawa.keruta.kidi.domain.privacy`）とユースケース（`...usecase.privacy`）を
  暗号方式から独立して定義する。暗号処理はポートとテスト用 Fake のみ（Phase 6-2 の
  `SignatureVerifier` と同じ扱い）。
- 永続化ポート（チャレンジ）は揮発的な 1 回限りを前提とする。属性値・秘密はポートへ渡す
  引数としてのみ扱い、保存しない。
- ユースケース: 提示チャレンジ発行 / 匿名提示生成 / 匿名提示検証。
- 検証結果は `VerifiedAnonymousProof`（識別子・エポック・主張名・検証時刻）だけを返す。

---

## 8. 未確定事項と検証項目

- **暗号方式の選定**: BBS+ / CL 署名 / 盲署名 + OR 証明。KMP 共通コードで利用できるライブラリの選定
- **発行と認証の連携**: 発行要求へ認証完了の検証済み証跡（`AuthenticationProof` 等）を
  紐付ける方法と、発行を認証済みユーザーの端末に限定する手順
- **述語 ZKP**: 範囲証明・所属証明等の proof の具体構成と、JWT に載せずに属性を伝える経路
  （要求モデル・端末側の充足判定は Phase 7-3 で実装済み）
- **失効アキュムレータ**: 累積値・非会員 witness の暗号構成、世代管理（版の扱い）、
  更新後の witness の配布・再生成の手順（モデル・更新フロー・提示検証統合は Phase 7-4 で実装済み）
- **エポック鍵との結び付け**: JWKS の `kid` と資格情報のエポックの照合（kidi-protocols.md §2-2）
- **匿名通信**: 通信ログ・タイミング相関への耐性（Phase 8）
- **相関耐性の検証**: 提示・検証結果に相関識別子が現れないことの構造テスト（本スライス）と、
  実装後の通信・タイミング分析（後続）

---

## 9. 実装ロードマップとの関係

- **Phase 7-1**: 提示のモデル・ポート・ユースケース・テスト（Issue #31）
- **Phase 7-2**: ブラインド発行フロー（モデル・ポート・ユースケース・テスト。Issue #33）
- **Phase 7-3**: 述語開示（要求モデル・端末側の充足判定・検証結果への記録。Issue #37）
- **Phase 7-4**: 失効アキュムレータと witness の提示検証統合（Issue #39）
- **Phase 7-5 以降**: 暗号方式の実装（infra）、述語 ZKP の proof、失効アキュムレータの暗号実装、匿名通信連携
- **Phase 8**: エポック鍵（DKG/JWKS）と提示検証の結び付け、P2P トランスポート
