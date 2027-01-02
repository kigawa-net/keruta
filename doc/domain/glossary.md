# 用語集

keruta プロジェクトで使用される主要な用語を定義する。

---

## 1. プロジェクトとモジュール

| 用語 | 説明 |
|------|------|
| keruta | 本プロジェクト全体の名称 |
| kodel | 共通ライブラリ。Res型、EntrypointDeferred、Kogger などを提供 |
| ktcp | Keruta Task Client Protocol。WebSocket + HTTP を用いた本プロジェクト独自のタスク管理プロトコル。Kotlin Multiplatform 対応 |
| ktse | Ktor タスクサーバー。Exposed/Flyway/MySQL を使用、二重トークン認証を実装 |
| ktcl-k8s | KTCP でタスクを受信し、Kubernetes Job として実行するクライアント |
| ktcl-front | 既存フロントエンド。React + Keycloak.js を使用 |
| kicl-web | 次世代フロントエンド。React Router v7 + Kotlin Multiplatform 共有ロジック |
| kicl | Kotlin Multiplatform モジュール。domain/usecase 層を含む |
| ktcl-claudecode | Claude Code 統合モジュール |
| kise | Keruta ID Server（計画中）。統合認証基盤として機能 |
| kicp | Keruta ID Client Protocol（Kigawa Identity Cross-domain Protocol）。分散型ID（Decentralized Identity）を利用したクロスドメインIDフェデレーションプロトコル |
| kidi | Keruta Identity。分散型・プライバシー重視のID基盤。Global ID 空間、Client/Verifier 二層構造、分散 JWT 発行を提供する。独立した事業者（Operator）間で信頼・権限・データを分散する（[kidi-design.md](kidi-design.md)） |

---

## 2. アーキテクチャと設計パターン

| 用語 | 説明 |
|------|------|
| Entrypoint パターン | 型安全な双方向メッセージルーティングの中核設計パターン |
| Entrypoint | メッセージ（Arg）を受け取り、処理を実行するインターフェース。`Entrypoint<C, A>` 形式 |
| Entrypoint Group | 受信メッセージを 14 種類に分類し、対応するエントリーポイントにルーティングする仕組み |
| Res\<T, E\> | 例外を使用しない関数型エラーハンドリングパターン。`Ok<T>` または `Err<E>` の結果を返す |
| EntrypointDeferred | 非同期処理の結果を表す型。`Res<T, E>` を含む |
| Kotlin Multiplatform (KMP) | JVM、JS、iOS など複数プラットフォームで動作する Kotlin コードを書く仕組み |
| DI パターン | 依存性注入。本プロジェクトでは DI フレームワークを使用せず、手動 Factory クラスで実装 |
| 純粋関数 | 同じ入力に対して常に同じ出力を返し、副作用を持たない関数。本プロジェクトで優先的に使用 |
| SOLID 原則 | オブジェクト指向設計の5つの原則。本プロジェクトで遵守 |

---

## 3. プロトコルと通信

| 用語 | 説明 |
|------|------|
| KTCP | Keruta Task Client Protocol。WebSocket + HTTP を用いた本プロジェクト独自のタスク管理プロトコル。Kotlin Multiplatform 対応 |
| IdP Client | Identity Provider Client。OIDC 等の認証プロバイダーと通信するクライアント |
| KTCP Client | KTCP プロトコルを使用してタスクサーバー（ktse）と通信するクライアント（例: ktcl-k8s） |
| KICP Client | KICP プロトコルを使用してクロスドメイン ID フェデレーションを行うクライアント（例: clientA、clientB） |
| WebSocket | 全二重通信を提供するプロトコル。KTCP の基盤 |
| ClientMsg | クライアントから送信されるメッセージの sealed インターフェース。ポリモーフィックシリアライズに対応 |
| ServerMsg | サーバーから送信されるメッセージの sealed インターフェース。ポリモーフィックシリアライズに対応 |
| ReceiveUnknownArg | 受信メッセージの型を判定するためのクラス |
| SendXxxArg | サーバーからクライアントへ送信されるメッセージのパラメータ型 |
| KerutaSerializer | シリアライゼーションのインターフェース |
| JsonKerutaSerializer | kotlinx.serialization を使用した JSON シリアライザ実装 |
| ClientMsgTypeSerializer | ClientMsg の型判別子シリアライザ |
| ServerMsgTypeSerializer | ServerMsg の型判別子シリアライザ |

---

## 4. 認証とセキュリティ

| 用語 | 説明 |
|------|------|
| OIDC | OpenID Connect。標準的な認証プロトコル |
| IdP | Identity Provider。認証提供者（Auth0、Keycloak など） |
| JWT | JSON Web Token。認証や情報交換に使用されるトークン形式 |
| JWK | JSON Web Key。公開鍵を JSON 形式で表現したもの |
| JWKS | JWK Set。複数の JWK をまとめたもの |
| JwksUrl | JWKS を取得するための URL |
| 二重トークン認証 | ユーザー JWT（OIDC）とプロバイダー JWT の両方を検証する ktse の認証方式 |
| User Token | ユーザーの IdP が発行する JWT |
| Provider Token | プロバイダーの IdP が発行する JWT |
| Register Token | KICP で使用されるクロスドメイン登録用トークン。1回使用で削除される |
| IdentityId | OIDC の `issuer:subject` から生成される一意のユーザー識別子 |
| RegisterId | 登録元の IdentityId。KICP で使用 |
| Session | 認証済みユーザーのセッション。状態を管理 |
| AuthenticatedSession | 認証完了後に確立されるセッションオブジェクト |
| OidcSession | ktcl-k8s で使用される OIDC ベースのセッション |
| PKCE | Proof Key for Code Exchange。認可コードインターセプション攻撃を防ぐセキュリティ機構 |
| code_verifier | PKCE で使用される 43-128 文字のランダム文字列 |
| code_challenge | `BASE64URL(SHA256(verifier))` で生成される PKCE チャレンジ文字列 |
| RS256 | RSA 2048-bit 署名アルゴリズム。JWT の署名に使用 |
| LRU Cache | Least Recently Used キャッシュ。JWKS のキャッシュに使用（最大8発行者） |
| GlobalId | kidi ネットワーク全体で一意の識別子。認証情報を変更しても変化しない。保持するのは Identity Client のみで、アプリケーション・Client には開示しない |
| ServiceScopedId | アプリケーション単位の仮名ID。`PseudonymDeriver(GlobalId, ApplicationId)` で導出され、GlobalId と結び付かない |
| SessionId | セッション単位の識別子。セッション終了とともに無効化される |
| ApplicationId | 仮名IDの導出先となるアプリケーションの識別子 |
| Identity | kidi における主体（User / Organization / Service / Agent / Device / Node）。GlobalId と認証情報の参照を持つ |
| Identity Client | ユーザー端末上のコンポーネント。GlobalId を保持し、ServiceScopedId を導出して Client に渡す |
| Client | kidi でアプリケーションを接続する層（旧称: Authenticator）。OIDC/OAuth を提供し、認証情報と GlobalId を保持しない |
| Verifier | kidi で認証手段（Email/OTP/Passkey/公開鍵/外部連携）を提供するノード |
| Verifier Network | Verifier の集合体。認証証明の検証・閾値署名による JWT 発行・分散合意を担当する |
| 事業者（Operator） | kidi ネットワークに独立して参加し、Client・Verifier・Issuer などの機能を運用する組織。権限（投票権・JWT 発行権）は事業者単位で付与され、ノード数では増やせない |
| VerifierBinding | Identity が保持する「認証手段（credentialId / verifierType）をどの事業者が担当するか」の参照。識別子のみで属性値は持たず、追加・変更・削除はユーザー自身が行う |
| PseudonymDeriver | GlobalId と ApplicationId から ServiceScopedId を導出するポート。HMAC 実装は infra 層で提供 |
| 閾値署名（t-of-n） | n 個のうち t 個の部分署名で合成する署名。kidi では n = active 事業者数、t = ⌈2n/3⌉ で、単一事業者が任意の JWT を発行できないようにする（[kidi-protocols.md](kidi-protocols.md) §2） |
| DKG | Distributed Key Generation（分散鍵生成）。参加者が共同で秘密鍵を生成し、単一の当事者が全体の鍵を知らない状態を作る |
| エポック | active 事業者の集合の単位。集合が変わると新エポックで DKG をやり直し、JWKS を更新する |
| 復旧手段（Recovery） | 端末紛失・全認証手段の喪失時に Identity を復旧するための専用の認証手段。初回セットアップ時にユーザーが保管し、通常ログインには使わない（[kidi-identity-lifecycle.md](kidi-identity-lifecycle.md) §5） |
| 匿名資格情報（AnonymousCredential） | 認証成功後にユーザー端末のみが保持する資格情報。秘密と検証済みの主張を持ち、ネットワークへは送らず提示に変換する。エポックに紐付く（[kidi-privacy.md](kidi-privacy.md) §3） |
| ブラインド発行 | 端末の秘密・属性値を発行側に渡さずに、ブラインド署名で匿名資格情報を発行する方式。要求（`CredentialIssuanceRequest`）→ 応答（`CredentialIssuanceResponse`）→ 端末でのアンブラインドの 2 往復で行う（[kidi-privacy.md](kidi-privacy.md) §3-3） |
| 匿名認証証明（AnonymousPresentation） | 匿名資格情報の所有・有効性・開示主張をゼロ知識証明（proof）で示す提示。credentialId / GlobalId / 安定仮名を含めない（[kidi-privacy.md](kidi-privacy.md) §4） |
| 提示チャレンジ（PresentationChallenge） | 匿名提示のために毎回発行する 1 回限り・期限付きのチャレンジ。`audience` / `requestDigest` / 要求する主張名 / 現エポックに束縛する（[kidi-privacy.md](kidi-privacy.md) §4） |
| 選択的属性開示 | 検証に必要な主張名だけを開示し、要求外の属性を含めないこと。検証結果には主張名だけを残し属性値は残さない（[kidi-privacy.md](kidi-privacy.md) §5） |
| 述語開示（ClaimPredicate） | 属性の値を明かさずに「条件を満たすこと」だけを証明する開示。演算子（EQUALS / IN_SET / GREATER_THAN_OR_EQUAL / LESS_THAN_OR_EQUAL）と条件値を要求し、端末は充足判定のうえ proof に証明を含める（[kidi-privacy.md](kidi-privacy.md) §5） |
| 失効アキュムレータ（RevocationAccumulator） | エポックごとの失効済み credential 集合を圧縮した公開状態（epoch / version / value）。個々の credentialId は含まず、提示者が失効していないことを credentialId を明かさずに証明できるようにする（[kidi-privacy.md](kidi-privacy.md) §6） |
| 失効 witness（RevocationWitness） | 端末のみが保持する非会員 witness（epoch / version / value）。現版のアキュムレータに対する非会員証明を提示の proof に含めるために使う（[kidi-privacy.md](kidi-privacy.md) §6） |

---

## 5. データベース

| 用語 | 説明 |
|------|------|
| Exposed | Kotlin の SQL フレームワーク。データベースアクセスに使用 |
| Flyway | データベースマイグレーションツール。起動時に自動実行 |
| MySQL | リレーショナルデータベース。keruta で使用（バージョン 9.7） |
| HikariCP | データベース接続プール。最大プールサイズは10 |
| PersisterSession | データ永続化のインターフェース。`verify()` メソッドを提供 |
| AuthenticatedPersisterSession | 認証後の永続化セッションインターフェース。タスク作成などが可能 |
| DbPersisterSession | PersisterSession の ktse 実装 |
| DAO | Data Access Object。データベースアクセスを抽象化するオブジェクト（例: UserDao） |
| Flyway マイグレーション | `V001__xxx.sql` 形式のマイグレーションファイル。`ktse/src/main/resources/db/migration/` に配置 |
| テーブル | user、user_idp、provider、queue、queue_user、task などのデータベース表 |

---

## 6. 開発と CI/CD

| 用語 | 説明 |
|------|------|
| Gradle | ビルドツール。バージョン 9.5.0 |
| buildSrc | Gradle のビルドロジックを集約するディレクトリ。バージョンやプラグインを一元管理 |
| Version.kt | `buildSrc/src/main/kotlin/` 内の依存バージョン一元管理ファイル |
| Conventional Commits | コミットメッセージの規約。`type(scope): 説明` 形式 |
| PR | Pull Request。コードのマージリクエスト。`develop` ブランチをベースに作成 |
| CI/CD | 継続的インテグレーション/継続的デプロイ。GitHub Actions を使用 |
| Renovate | 依存パッケージの自動更新ツール。毎晩19:00に実行 |
| Harbor | コンテナイメージレジストリ（`harbor.kigawa.net`） |
| ArgoCD | Kubernetes の継続的デプロイツール。イメージ更新を自動検知してデプロイ |
| Docker | コンテナ化ツール。各モジュールのイメージをビルド |

---

## 7. エラー型

| 用語 | 説明 |
|------|------|
| KtcpErr | KTCP プロトコルエラーの基底インターフェース |
| KtcpServerErr | KTCP サーバー関連エラー |
| UnauthenticatedErr | 未認証エラー。認証前の操作で発生 |
| VerifyErr | トークン検証エラー基底 |
| VerifyFailErr | トークン検証失敗エラー |
| VerifyUnsupportedKeyErr | 未対応の署名アルゴリズムエラー |
| DeserializeErr | メッセージデシリアライズエラー |
| ResponseErr | レスポンス処理エラー |
| EntrypointNotFoundErr | 対応するエントリーポイントが見つからないエラー |
| IllegalFormatDeserializeErr | 不正形式のデシリアライズエラー |
| InvalidTypeDeserializeErr | 無効な型のデシリアライズエラー |
| KicpErr | KICP プロトコルエラーの基底インターフェース |
| JwksFetchErr | JWKS 取得失敗エラー |
| TokenVerificationErr | JWT 検証失敗エラー |
| RegisterTokenNotFoundErr | 登録トークンが未発見または使用済みエラー |
| RegisterTokenExpiredErr | 登録トークン期限切れエラー |
| PeerVerificationErr | ピアサーバー検証失敗エラー |
| BackendErr | KTSE バックエンドエラー基底 |
| NoSingleRecordErr | 単一レコードが見つからないエラー |
| MultipleRecordErr | 複数レコードが存在するエラー |
| KiseErr | kise モジュールエラー基底 |
| InvalidTokenErr | 無効なトークンエラー |
| TokenExpiredErr | トークン期限切れエラー |
| ProviderNotFoundErr | プロバイダーが見つからないエラー |
| SessionNotFoundErr | セッションが見つからないエラー |
| UserNotFoundErr | ユーザーが見つからないエラー |
| K8sErr | Kubernetes 関連エラー基底 |
| JobWatchErr | K8s Job 監視エラー |

---

## 8. その他

| 用語 | 説明 |
|------|------|
| Kogger | kodel で提供されるログユーティリティ |
| Coroutine | Kotlin の非同期処理フレームワーク。WebSocket 通信などで使用 |
| Fritz2 | Kotlin/JS のリアクティブフレームワーク |
| React Router v7 | フロントエンドのルーティングフレームワーク（kicl-web で使用） |
| Keycloak.js | Keycloak の JavaScript クライアント（ktcl-front で使用） |
| Claude Code | Anthropic のコード生成ツール。ktcl-claudecode で統合 |
