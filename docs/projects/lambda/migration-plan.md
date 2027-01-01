# Lambda移行 - 詳細計画と仕様

> **この移行は2026-07-25に完了した。この文書は過去の記録である。**
> 完了日は、EC2関連の課金が発生した最後の日と、撤去のPRをマージした日（どちらも2026-07-25）から推定した。
> 本番はLambdaで動いており、EC2とEIPは撤去済み。本文の「現状」「現行」や、
> 7.8節の「現在」は移行前の構成を指す。
>
> チェック欄は、2027-01-01に確認できた項目だけを更新し、ほかは当時のまま残している。
> 未チェックは未実施を意味しない。フェーズごとの進捗は[README](./README.md)を参照。

## 目次

- [全体方針](#全体方針)
- [事前調査の結果](#事前調査の結果)
- [フェーズ1: 死んだRedisコードの削除](#フェーズ1-死んだredisコードの削除)
- [フェーズ2: セッションOAuth-stateのステートレス化](#フェーズ2-セッションoauth-stateのステートレス化)
- [フェーズ3: DBマイグレーションを起動時処理から分離](#フェーズ3-dbマイグレーションを起動時処理から分離)
- [フェーズ4: コンテナイメージの最適化](#フェーズ4-コンテナイメージの最適化)
- [フェーズ5: ECRリポジトリとGitHub-Actions-OIDC連携](#フェーズ5-ecrリポジトリとgithub-actions-oidc連携)
- [フェーズ6: Lambda-Web-Adapterの組み込み](#フェーズ6-lambda-web-adapterの組み込み)
- [フェーズ7: Lambda関数とテスト用API-Gatewayの構築計測](#フェーズ7-lambda関数とテスト用api-gatewayの構築計測)
- [フェーズ8: 本番切り替え](#フェーズ8-本番切り替え)
- [フェーズ9: EC2EIP撤去](#フェーズ9-ec2eip撤去)
- [リスクとロールバック戦略](#リスクとロールバック戦略)

---

## 全体方針

### 目標
- **ダウンタイム**: なし（API Gatewayの統合先切り替えのみ）
- **リスク管理**: アプリ側の変更はすべて現行EC2上で本番検証してから移行する
- **不可逆性の後置**: EC2/EIPの削除は最終フェーズ。それまでは常にEC2へ即時ロールバックできる

### 戦略: アプリのステートレス化を先行させる

```text
現状:   API GW → Lambda http_proxy → EC2 (Ktor, プロセス内に状態)
中間:   API GW → Lambda http_proxy → EC2 (Ktor, ステートレス)  ← ここまでEC2上で検証
移行後: API GW → Lambda (Ktor, ステートレス)
```

**メリット**:
- ステートレス化の退行（ログイン不可、OAuth失敗）をEC2上で先に検出できる
- Lambda切り替え時に変わるのは「実行環境」だけになり、切り分けが容易
- 同じコンテナイメージがEC2でもLambdaでも動くため、イメージ変更も事前検証できる

---

## 事前調査の結果

計画の前提となる調査結果を記録する。

### Redisは使われていない

| 箇所 | 状態 |
|------|------|
| `AuthenticationModule.kt:18` | `SessionStorageRedis(...)` がコメントアウトされ `SessionStorageMemory()` が使用中 |
| `ApplicationConfigurationModule.kt:32-35` | `JedisPool` はKoinに登録済みだが、Koinの `single` は遅延生成であり `createdAtStart` もない。唯一の利用者 `SessionStorageRedis` が無効なため**一度もインスタンス化されない** |
| `libs.versions.toml:42,73` | `redis = { module = "redis.clients:jedis", ... }` は正常な定義で、`kottage` bundleにも含まれている。つまりjedisはクラスパスに載っており `SessionStorageRedis.kt` はコンパイルされている。**依存は存在するが実行時に到達しない**という状態 |
| `docker-compose.yml` | `redis` コンテナは起動するが誰も接続していない |

→ **ElastiCacheは不要。当初想定した最大の障壁は存在しなかった。**

### プロセス内に状態を持つ箇所（Lambdaでの障壁）

| # | 箇所 | 内容 | Lambdaでの影響 |
|---|------|------|---------------|
| 1 | `Sessions.kt:19` | `UserSession` が `SessionStorageMemory` | 実行環境が増減するとログアウトされる |
| 2 | `Sessions.kt:31` | `ClientSession` が `SessionStorageMemory` | 同上 |
| 3 | `Sessions.kt:43` | `CsrfTokenSession` が `SessionStorageMemory` | CSRF検証が失敗する |
| 4 | `AuthenticationModule.kt:20` | `pre-oauth-states` が `mutableMapOf` | **OAuth開始とコールバックが別環境に着弾するとサインイン失敗**。最も確実に壊れる |
| 5 | `AuthenticationModule.kt:23` | `StatelessHmacNonceManager` の鍵が `generateNonce()` によるプロセス毎のランダム値 | 環境間でnonce検証が不一致になる |

なお `SessionStorage` はKoinの `factory` として登録されているため、`get()` 3回でそれぞれ別インスタンスが生成されている。セッション種別ごとに独立したストアになっている。

### マイグレーションが起動時に走る

`Application.kt:34` の `initializeDatabase(get())` により、Flywayマイグレーションがアプリ起動時に実行される（`repository/Migration.kt`）。Lambdaではコールドスタート毎に実行されることになり、同時実行時の競合とコールドスタート時間の増大を招く。

### その他の確認事項

- `RequestHook` の `MutableList`（`RequestHook.kt:55`）は設定時に構築されるもので、リクエスト間の状態ではない → 問題なし
- `ktor.hooks` の `requestTo` は `VERCEL_DEPLOY_HOOK` への外部HTTPリクエスト → 非VPC Lambdaから問題なく到達する
- CORS許可ホストは `miyado.dev` / `www.miyado.dev`、APIは `kottage.miyado.dev` → 同一登録可能ドメインなので `SameSite=Strict` は維持できる
- `aws_apigatewayv2_vpc_link`（`api_gateway.tf:6`）は統合が `AWS_PROXY`/`INTERNET` のため未使用。HTTP APIのVPC Linkは無料だが不要なリソース

---

## フェーズ1: 死んだRedisコードの削除

**ブランチ**: `feature/phase1-lambda-remove-redis`
**リスク**: 極小（挙動変更なし）
**依存**: なし（即着手可）

### タスク

- [ ] `SessionStorageRedis.kt` を削除
- [ ] `RedisConfiguration.kt` を削除
- [ ] `ApplicationConfigurationModule.kt` から `RedisConfiguration` / `JedisPool` のKoin登録と関連importを削除
- [ ] `AuthenticationModule.kt:18` のコメントアウトされた行を削除
- [ ] `application.conf` の `redis { ... }` ブロックを削除
- [ ] `libs.versions.toml` の `redis` 定義（42行目）と `kottage` bundleからの参照（73行目）を削除
      → jedisがクラスパスから外れるため、`SessionStorageRedis.kt` の削除と同時に行う必要がある
- [ ] `docker-compose.yml` から `redis` サービスと `web` の `depends_on: redis` を削除
- [ ] `.ci.env` から `REDIS_HOST` を削除（`.env`, `.db-env` にも存在すれば同様）

### 成功条件

- [ ] `./gradlew build` が通る
- [ ] 既存のテストがすべてパスする
- [ ] `docker compose up` でローカル環境が起動する
- [ ] 挙動の変更が一切ないこと（`SessionStorageMemory` のまま）

---

## フェーズ2: セッション/OAuth stateのステートレス化

**ブランチ**: `feature/phase2-lambda-stateless-session`
**リスク**: **高**（認証機能全体に影響）
**依存**: フェーズ1（`AuthenticationModule.kt` / `application.conf` で競合するためrebase前提）

このフェーズが本プロジェクトの技術的な核心。**現行EC2にデプロイして本番検証まで行う。**

### 2.1 署名鍵の導入と保管

**現状**: セッション用の署名鍵は**存在しない**。サーバー側メモリ保持のため、
cookieにはKtorが生成した不透明なIDしか入っておらず、署名の必要がなかった。

唯一存在するHMAC鍵は `StatelessHmacNonceManager(key = generateNonce().toByteArray())`
（`AuthenticationModule.kt:23`）だが、これは**プロセス起動ごとにランダム生成**され
メモリ上にのみ存在する。副作用として**アプリ再起動を跨いだOAuthフローは現在も失敗する**
（既存の軽微なバグ）。2.6の固定化で解消される。

タスク:

- [ ] 環境変数 `SESSION_SIGN_KEY`（16進文字列）を追加し `application.conf` に配線
- [ ] 起動時に未設定・短すぎる場合はfail fastさせる（本番で無防備な鍵が使われるのを防ぐ）
- [ ] ローカル開発用のデフォルト値を `.ci.env` 等に用意

#### 鍵のライフサイクル

| 項目 | 内容 |
|------|------|
| 生成 | `openssl rand -hex 32`（256bit。HmacSHA256に対応） |
| source of truth | `backend/infra/sensitive.tfvars`（gitignore済み・git追跡外を確認済み） |
| フェーズ2〜8（EC2稼働中） | EC2上の `.env` に手動配置（DB認証情報と同じ運用。gitignore済み） |
| フェーズ7以降（Lambda） | Terraformが `sensitive.tfvars` から読み、Lambda環境変数に設定 |
| 緊急時の全セッション失効 | 鍵をローテーションする（全トークンが即座に無効化される） |

> **移行期の必須条件**: フェーズ2でEC2の `.env` に置いた鍵と、フェーズ7でLambda環境変数に
> 設定する鍵は**同一の値でなければならない**。異なるとフェーズ8の切り替え時点で
> 全ユーザーがログアウトされる。

#### 決定: AWS Secrets Managerは使わない

Secrets Managerは1シークレットあたり**$0.40/月**かかり、本プロジェクトの削減額$3.65/月の
11%を鍵1本で消費してしまう。Lambda環境変数は既定でKMS暗号化されて保存されるため、
個人ブログの要件には十分であり、既存の `sensitive.tfvars` 運用とも一貫する。
無料の代替としてSSM Parameter StoreのSecureString（標準パラメータ）も選択肢に残す。

### 2.2 3種のセッションをステートレス化

`Sessions.kt` の3つの定義から `storage` 引数を外し、署名変換を付与する。

- [ ] `UserSession`（cookie）
- [ ] `ClientSession`（cookie）
- [ ] `CsrfTokenSession`（header）

```kotlin
cookie<UserSession>("user_session") {
    cookie.httpOnly = false
    cookie.extensions["SameSite"] = "Strict"
    cookie.maxAgeInSeconds = sessionExpiration.seconds
    transform(SessionTransportTransformerMessageAuthentication(signKey))
}
```

- [ ] `AuthenticationModule.kt` の `factory<SessionStorage>` 登録を削除

**cookieサイズ**: 3種いずれも数十バイト程度であり4KB上限に対して余裕がある。

#### 決定: 暗号化はせずMACのみとする

セッションの中身は以下の通りで、いずれも秘匿性を必要としない。

```kotlin
data class UserSession(val id: Long = 0)                                // ユーザーIDのみ
data class ClientSession(val token: String)
data class CsrfTokenSession(val token: String, val clientSession: ClientSession)
```

- `UserSession.id` はAPIが通常返す値であり秘密ではない
- CSRFトークンは `X-CSRF-TOKEN` ヘッダでクライアントに渡している値であり、隠す意味がない
- 暗号化すると鍵が2本（暗号鍵・署名鍵）になり管理コストだけが増える

なお `com.auth0:java-jwt` は既に依存に含まれるが、これはGoogleのOIDC IDトークン検証用
（`service/oauth/OauthGoogleService.kt`）であり自前セッションとは無関係。**JWTは導入しない。**
Ktorのセッション機構を維持する方が変更範囲が小さい。

### 2.3 有効期限の署名（ステートレス化で新たに開く穴への対処）

Ktorの `SessionTransportTransformerMessageAuthentication` はペイロードに署名するだけで、
**有効期限を持たない**。期限はcookieの `maxAge` に依存するが、これはクライアント側の値であり
サーバーは強制できない。結果として、一度発行された正当なトークンは**無期限に再利用可能**になる。

現状の `SessionStorageMemory` はサーバー側にエントリを持つためこの穴は存在しない。
つまりステートレス化によって**新たに開く穴**であり、必ず対処する。

- [ ] `UserSession` に有効期限フィールドを追加し、**署名対象のペイロードに含める**

```kotlin
data class UserSession(val id: Long = 0, val expiresAt: Long = 0)
```

- [ ] サーバー側で署名検証後に `expiresAt` を検証し、期限切れなら未認証として扱う
- [ ] **絶対期限**とする（サインイン時に7日後を刻み、以後更新しない）
      — 現状の `sessionExpiration = Duration.ofDays(7)` の挙動に一致させる。
      スライディング期限は漏洩トークンを延命させるため採用しない

**この対処で閉じる穴**:

| 脅威 | 対処後 |
|------|--------|
| 期限を改ざんして延長する | ✅ 防げる（payloadが変わりMACが不一致になる） |
| 期限切れトークンを無期限に再利用する | ✅ 防げる（署名済みexpiresAtで判定） |
| 有効期間内に漏洩したトークンを使われる | ❌ 原理的に防げない（トークンが正当なため） |
| サインアウトで即座に無効化する | ❌ 原理的に防げない |

下2つはステートレス方式（JWTを含む）に共通のトレードオフであり、
失効リストを持たない限り解決しない。**緊急時の全セッション失効手段として
`SESSION_SIGN_KEY` のローテーションを用意する**（鍵を変えれば全トークンが無効化される）。

### 2.4 cookie属性の修正（Secure / httpOnly）

現状 `Sessions.kt` の3定義すべてで `cookie.secure = false` / `cookie.httpOnly = false` になっている。
ステートレス化によりcookieは「不透明なセッションID」から「署名済みの資格情報そのもの」に変わり、
盗難時の影響が構造的に大きくなる（`expiresAt` まで有効で失効不能）。したがって同時に修正する。

- [ ] Production時に `cookie.secure = true` にする
- [ ] `cookie.httpOnly = true` にする
- [ ] 既存のTODOコメント（`Sessions.kt:25-27` 等）を削除する

#### `secure = true` が安全である根拠

既存のTODOコメントは「lb -> app is http なのでsecureにできない」としているが、**これは誤診である**。
`Secure` 属性はブラウザ向けの指示であり、効くのは**ブラウザ ↔ API Gatewayの区間のみ**。
この区間はACM証明書によるHTTPS（TLS 1.2必須）であり、内部のHTTP区間はブラウザから見えない。

```text
ブラウザ ──HTTPS(ACM)──> API Gateway ──HTTP──> Lambda ──HTTP──> EC2
         ↑ Secureが効くのはここだけ    ↑ ブラウザはこの区間を認識しない
```

#### `httpOnly = true` が安全である根拠

フロントエンドを調査した結果、**JavaScriptはcookieを一切読んでいない**。

| 確認項目 | 結果 |
|---------|------|
| `user_session` / `client_session` / `document.cookie` の参照 | **0件** |
| CSRFトークンの取得元 | レスポンスヘッダ（`frontend/src/repository/kottageClient.ts:36`）。cookieではないため `httpOnly` の影響を受けない |
| cookieの送信方法 | `credentials: 'include'` によりブラウザが自動送信（同 `:93`） |

- [ ] 変更後、実ブラウザでサインイン・記事投稿・CSRF再試行が動作することを確認する

### 2.5 OAuth stateのステートレス化

- [ ] `PreOauthState`（`redirectUrl`, `userId`, `nonce` の3フィールド）をシリアライズしHMAC署名したトークンを、OAuthの `state` パラメータ自体に埋め込む
- [ ] コールバック側で署名検証してデコードする
- [ ] `pre-oauth-states` のKoin登録（`AuthenticationModule.kt:20`）を削除
- [ ] `RouteModule.kt:28`, `Application.kt:59`, `RoutingTest.kt:83` の参照を更新
- [ ] stateトークンに有効期限を含め、リプレイを防ぐ

### 2.6 nonce鍵の固定化

- [ ] `StatelessHmacNonceManager` の `key` を `SESSION_SIGN_KEY` 由来の固定値に変更

### 成功条件

- [ ] `./gradlew build` とテストがパスする
- [ ] ローカルでサインイン → リロード → サインアウトが正常動作
- [ ] ローカルでGoogle OAuthサインインが成功する
- [ ] CSRFトークンを要求するエンドポイント（POST/PATCH/DELETE）が動作する
- [ ] **アプリを再起動してもセッションが維持される**（ステートレス化できた証明）
- [ ] 本番EC2にデプロイし、実ブラウザでサインイン・OAuth・記事投稿を確認

### 補足: 既存ユーザーへの影響

現状 `SessionStorageMemory` のためデプロイごとに全セッションが失われている。
したがってステートレス化による「一度のログアウト」は退行ではなく、むしろ改善となる。

---

## フェーズ3: DBマイグレーションを起動時処理から分離

**ブランチ**: `feature/phase3-lambda-separate-migration`
**リスク**: 中（デプロイ順序に依存が生まれる）
**依存**: なし（フェーズ2と並行可能）

### タスク

- [ ] `CliEntrypoint.kt` に `migrate` サブコマンドを追加し、マイグレーションのみ実行して終了できるようにする
- [ ] `Application.kt:34` の `initializeDatabase(get())` を環境変数 `RUN_MIGRATION_ON_STARTUP` でガードする
      （ローカル開発の利便性を保つためデフォルトは `true`、本番Lambdaでは `false`）
- [ ] `delivery.yml` にデプロイ前のマイグレーション実行ステップを追加
- [ ] マイグレーション失敗時はデプロイを中止する

### 成功条件

- [ ] `migrate` サブコマンドが単体で成功する
- [ ] `RUN_MIGRATION_ON_STARTUP=false` でアプリが起動し、マイグレーションを実行しない
- [ ] `RUN_MIGRATION_ON_STARTUP` 未設定時は従来通り起動時に実行される
- [ ] 既存のテストがパスする

---

## フェーズ4: コンテナイメージの最適化

**ブランチ**: `feature/phase4-lambda-slim-image`
**リスク**: 低
**依存**: なし（即着手可）

現状の `miyado/kottage:latest` は展開後511MB。`installDist` の出力を動かすだけならJDKは不要。

### タスク

- [ ] ベースイメージを `jdk` から `jre` に変更（`mise-java-docker-tag.sh` が組み立てるタグの見直しを含む）
- [ ] `microdnf install findutils` が起動スクリプトに本当に必要か確認し、不要なら削除
- [ ] 不要な `EXPOSE 8080:8080` の記述を整理
- [ ] **arm64（Graviton）へ移行する**（承認済みの決定事項。Lambda料金が2割安くなる）
      — `eclipse-temurin` のarm64対応タグを使用し、`mise-java-docker-tag.sh` の出力を確認する
      — 現行EC2は `t2.nano`（x86_64）のため、arm64イメージはEC2では動作しない。
        したがって**フェーズ4以降のイメージ検証はEC2では行えず、ローカル（Apple Silicon）と
        フェーズ7のLambda上で行う**。フェーズ6の「EC2で事前検証する」前提はarm64採用により
        成立しなくなる点に注意
      — もしくはマルチアーキテクチャイメージ（buildxで amd64/arm64 両対応）としてpushし、
        EC2での検証経路を維持する。**こちらを推奨**

### 成功条件

- [ ] イメージサイズが有意に縮小する（目標: 300MB以下）
- [ ] `docker compose up` でアプリが正常に起動する
- [ ] `curl /api/v1/health` が成功する
- [ ] 本番EC2で正常動作する

---

## フェーズ5: ECRリポジトリとGitHub Actions OIDC連携

**ブランチ**: `feature/phase5-lambda-ecr`
**リスク**: 低（追加のみ。既存のDocker Hub経路は維持）
**依存**: なし（即着手可）

### タスク

#### Terraform

- [ ] `aws_ecr_repository` を追加（`ecr.tf`）
- [ ] `aws_ecr_lifecycle_policy` で直近10世代のみ保持
- [ ] GitHub Actions用の `aws_iam_openid_connect_provider`（`token.actions.githubusercontent.com`）を追加
- [ ] ECR push権限を持つIAMロールを追加。信頼ポリシーは `hmiyado/kottage` リポジトリに限定する

#### CI

- [ ] `delivery.yml` に `aws-actions/configure-aws-credentials`（OIDC）と `aws-actions/amazon-ecr-login` を追加
- [ ] **Docker HubとECRの両方にpushする**（移行期間中はEC2がDocker Hubから取得し続けるため）
- [ ] `permissions: id-token: write` をジョブに付与

### 成功条件

- [ ] `terraform apply` が成功しECRリポジトリが作成される
- [ ] `delivery.yml` の実行でECRに `:latest` と `:${version}` がpushされる
- [ ] 既存のDocker Hub pushが引き続き成功する
- [ ] ライフサイクルポリシーが設定されていることをコンソールで確認

---

## フェーズ6: Lambda Web Adapterの組み込み

**ブランチ**: `feature/phase6-lambda-web-adapter`
**リスク**: 低（Lambda外では拡張が無視されるため）
**依存**: フェーズ4（`Dockerfile` で競合）、フェーズ5（push先が必要）

### 設計の要点

Lambda Web Adapterは `/opt/extensions/` に置かれるLambda拡張であり、
**Lambdaランタイム以外の環境では起動されない**。したがって同じイメージがEC2でもLambdaでも動く。
これによりイメージ変更を本番EC2で事前検証できる。

### タスク

- [ ] `Dockerfile` にアダプタのCOPYと環境変数を追加

```dockerfile
COPY --from=public.ecr.aws/awsguru/aws-lambda-adapter:0.9.1 /lambda-adapter /opt/extensions/lambda-adapter
ENV AWS_LWA_PORT=8080
ENV AWS_LWA_READINESS_CHECK_PATH=/api/v1/health
ENV AWS_LWA_ASYNC_INIT=true
```

- [ ] アダプタの最新バージョンを確認して固定する（`0.9.1` は暫定値）
- [ ] **arm64版のアダプタを使う**（フェーズ4でarm64採用を決定済み）
- [ ] `AWS_LWA_ASYNC_INIT=true` によりJVMの初期化が10秒のINIT枠を超えても継続できることを確認

### 成功条件

- [ ] イメージがビルドできる
- [ ] **同じイメージが `docker compose up` で従来通り起動する**（EC2での動作を壊していない証明）
- [ ] 本番EC2にデプロイして正常動作する
- [ ] ECRにpushされる

---

## フェーズ7: Lambda関数とテスト用API Gatewayの構築＋計測

**ブランチ**: `feature/phase7-lambda-function`
**リスク**: 低（本番経路には一切触れない）
**依存**: フェーズ2, 3, 5, 6

> **訂正（2026-07-25）**: 当初「依存: フェーズ5, 6」としていたが不正確だった。
> フェーズ2（セッション/OAuth stateのステートレス化）とフェーズ3
> （マイグレーションの起動時処理からの分離）も実質的な依存である。
>
> - **フェーズ2への依存**: 7.6の機能検証（サインイン・Google OAuth・CSRF）が
>   意味を持つのは、セッション/OAuth stateがステートレス化された後だけである。
>   ステートレス化前のコードをLambda上で動かすと、実行環境が複数並走・入れ替わる
>   ことで確実に失敗し、検証にならない
> - **フェーズ3への依存**: 7.5のコールドスタート計測は、起動時にFlyway
>   マイグレーションが走らない（`RUN_MIGRATION_ON_STARTUP=false`）状態で行わないと
>   数値が汚染される。フェーズ3が導入したこのフラグが無ければ、計測値は
>   マイグレーション込みの時間になり、Lambda自体の起動コストを切り分けられない。
>   なお本番運用では8.3の判断により`true`に戻している
>
> フェーズ5・6への依存（ECRリポジトリ・Lambda Web Adapter組み込み済みのイメージが
> 必要）は従来通り。

本番のAPI Gatewayとは**別のHTTP API**を作り、そこで完全に検証する。

### 7.1 Terraform

- [x] `aws_lambda_function`（`package_type = "Image"`, `image_uri` はECR）を追加。**`vpc_config` は付けない**
- [x] メモリは1024MBから開始し、計測結果で調整
- [x] `timeout` は29秒以下（API Gateway HTTP APIの統合タイムアウト上限が30秒）
- [x] 環境変数を設定: DB接続情報、`SESSION_SIGN_KEY`、OAuth関連、`VERCEL_DEPLOY_HOOK`、`RUN_MIGRATION_ON_STARTUP=false`、`DEVELOPMENT=false`
      （`RUN_MIGRATION_ON_STARTUP`は7.5の計測を汚染しないためfalseにしていた。
      フェーズ8で`true`に変更している。経緯は8.3）
- [x] `aws_cloudwatch_log_group` を明示的に作成し保持期間を設定（14日程度）
実装は `backend/infra/lambda_app.tf`（Lambda本体・ロググループ・IAMロール）。
環境変数の完全な一覧は本フェーズの7.7節を参照。
計測と`terraform apply`は実施済み。計測結果は7.5節を参照。

#### 検証用エンドポイントはリポジトリに入れない

当初は検証用の `aws_apigatewayv2_api` を別途定義する計画だったが、取りやめた。
API Gatewayは1つ作るのに5リソース（api / integration / stage / route / lambda_permission）
必要で、フェーズ8で本番切り替えをしたら不要になる。**削除するためだけのPRがもう1本必要**に
なるうえ、リポジトリに本番構成ではないものが混ざって読み手を混乱させる。

一方で、**手作業でコンソールから作るのも避ける**。stateに存在しないリソースが
できると孤児化する。実際にこのプロジェクトでは、state を失った状態でapplyされた結果
API Gateway・ACM証明書・VPC linkが二重に作られ、2021〜2022年世代のリソースが
長期間放置されていた（本フェーズ着手時に import と削除で解消済み）。

したがって「**コミットはしないがTerraformでは管理する**」形をとる。

```text
1. 検証用の .tf を作る（コミットしない）
2. terraform apply → 検証
3. ファイルを削除して terraform apply → Terraformが片付ける
```

`terraform.tfstate` はローカルファイルでgitignore済みなので、これで完結し孤児も残らない。

##### 検証手段の使い分け

| 検証内容 | 手段 | 理由 |
|---|---|---|
| **コールドスタート計測** | `aws lambda invoke` に API GW v2形式の合成ペイロードを渡す | HTTPエンドポイント自体が不要。API Gatewayのオーバーヘッドを除いた**純粋なLambdaのコールドスタート**が測れるため、判断ゲートの数値として正確 |
| **機能検証**（cookie / CORS / OAuth） | `aws_lambda_function_url` を一時的に作成 | HTTPが必要。ただしAPI Gateway 5リソースではなく**1リソースで足りる**。無料で、ペイロード形式は API GW HTTP API と同じ2.0なのでLambda Web Adapterの挙動は変わらない。安定したURLが付くのでOAuthのコールバックURLとしてGoogle Cloud Consoleに登録できる |

### 7.2 マイグレーション実行の設計（フェーズ3で先送りした分）

フェーズ3のPRでは `migrate` サブコマンドの追加までに留め、CI/CDからどう呼び出すかは
本フェーズに先送りしていた。以下の流れを採用する。

```text
1. イメージをビルドしてECRにpush
2. マイグレーション用LambdaをOIDCで invoke（migrateサブコマンドを実行するイメージ）
3. マイグレーション成功を確認したら、アプリLambdaをPublishVersion し、
   エイリアス（例: kottage_app:live）の向き先を新バージョンに切り替える
```

この設計のメリット:

- **GitHub SecretsにDB認証情報を置かずに済む**。マイグレーションはAWS内（Lambda）で
  実行され、DBはAWS内からのみ到達可能なまま維持できる。CI側はLambdaを起動する
  IAM権限（`lambda:InvokeFunction`）だけ持てばよい
- **ダウンタイムの窓がマイグレーション実行時間＋数秒に縮まる**。現行EC2の
  `docker compose down && up`（起動時マイグレーション込み）よりも短くなる

このマイグレーション呼び出し用Lambda・エイリアス・関連IAMロールのTerraformは
**未実装**（本PRのスコープ外）。フェーズ8着手前に実装する。

### 7.3 expand/contractの規律（マイグレーションとデプロイの非アトミック性）

マイグレーションの適用とアプリのデプロイは、DBと実行環境が別システムである以上、
原理的に同一トランザクションにできない。現行のEC2構成は、これを
「ダウンタイムで実質的にアトミックに見せる」ことで回避している。
`docker compose down` でアプリを止めてからマイグレーション込みで起動し直すため、
利用者からは新スキーマと新コードが同時に切り替わる瞬間しか見えない。

Lambdaではこの「止めてから入れ替える」動作を再現できない。7.2の設計を採用しても、
マイグレーション実行からエイリアス切り替えまでの間、旧バージョンのLambdaが新スキーマに
対して稼働し続ける時間が生まれる（切り替え後に旧バージョンへロールバックした場合は、
逆に新コードが旧スキーマに対して稼働する時間が生まれる）。

したがって**expand/contractの規律**が本質的な対策になる。「マイグレーションNは、
アプリN-1とアプリNの両方から見て後方互換であること」を必須要件とする。具体的には:

- カラム削除・NOT NULL化・型変更などの破壊的な変更は、複数段階
  （expand → 移行 → contract）に分けて行う
- 1回のデプロイに含めるマイグレーションは「追加のみ」（カラム追加・テーブル追加・
  インデックス追加）を基本とする
- 破壊的な変更がどうしても必要な場合は、旧コードが新スキーマを読んでも壊れないことを
  レビュー時に明示的に確認する

### 7.4 DB接続のfreeze/thaw対策の検討

> **調査の結果、当初の想定と異なることが判明した。**
> `backend/src/main/kotlin/com/github/hmiyado/kottage/repository/Database.kt` の
> `DatabaseConfiguration.MySql.connect()` はExposedの
> `Database.connect(url, driver, user, password)` オーバーロードをそのまま
> 呼んでいるだけで、**HikariCPは導入されていない**。したがって「HikariCPの
> 最大プールサイズを1〜2に絞る」という当初のタスクは、そのままでは適用対象が
> 存在しない。
>
> このオーバーロードでのExposedの接続は、`transaction { }` ブロックの実行のたびに
> `DriverManager.getConnection()` で素のJDBC接続を確立し、ブロックの終了時に
> 切断する（コネクションプーリングを行わない）。つまり**Lambdaの呼び出しをまたいで
> 保持され続けるDBコネクションは存在しない**。freeze中にTiDB側がアイドル接続を
> 切断しても、次のリクエストは新しいTCP接続を張り直すだけなので、当初懸念していた
> 「freezeで壊れた古い接続を掴んで失敗する」という故障モードは原理的に発生しない。
>
> 代わりに実在するトレードオフは、**リクエスト毎にTCPハンドシェイク＋TLS
> ネゴシエーション（`sslMode=REQUIRED`）が発生するレイテンシコスト**である。
> これは7.5のp50/p95計測にそのまま現れるはずなので、そこで許容範囲かどうかを
> 判断する。
>
> **判断**: 現時点でのKotlinコードの変更は不要と判断する。計測の結果レイテンシが
> 問題になった場合は、以下を将来のタスクとして検討する（本PRのスコープ外、
> 実装しない）:
>
> - `HikariDataSource` を導入し、Exposedの `Database.connect(datasource = ...)`
>   オーバーロードに切り替える
> - `maximumPoolSize` を1〜2程度に絞る（Lambdaの同時実行数の分だけ実行環境が
>   増える点に注意。1環境あたりのプールサイズであり全体の上限ではない）
> - `idleTimeout` をfreezeが起きやすい間隔より短く設定し、freeze中に無効化された
>   接続をプールに残さないようにする
> - `connectionTestQuery` 相当のバリデーションを有効化し、borrow時に死んだ接続を
>   検知する
>
> これを採用する場合、プーリングを持ち込むこと自体が新たなfreeze/thawリスク
> （プール内の接続がfreeze中に切断される）を持ち込む点に注意し、上記設定と
> セットで導入すること。

### 7.5 計測（判断ゲート）

- [x] コールドスタート時間を計測（メモリ1024 / 1769 / 2048MBで比較）
- [x] ウォーム時のレイテンシを計測
- [x] 実行時間から月間コストを試算し無料枠に収まることを確認

**判断: Lambdaで進める。メモリは1769MBを採用する。**

計測は `aws lambda invoke` にAPI Gateway v2形式の合成ペイロードを渡して実施し、
数値はCloudWatch Logsの `REPORT` 行（`Init Duration` / `Duration`）から取得した。
API Gatewayを経由しないため、Lambda自身のコールドスタートを分離して測れている。

#### コールドスタート

| メモリ | Init Duration | ウォーム時 Duration（DBアクセスなし） |
|---|---|---|
| 1024MB | 9,823 ms | 10 ms |
| **1769MB** | **6,033 ms** | **6 ms** |
| 2048MB | 5,989 ms | 6 ms |

1769MBで1vCPU相当に達するため、それ以上メモリを積んでも改善しない。
**約6秒がこのアプリのコールドスタートの下限**と考えてよい。

なお1024MBの初回は `Duration 2,762ms + Init 9,823ms` で12.5秒課金された。
これは `AWS_LWA_ASYNC_INIT=true` がINITフェーズの10秒制限を超えた初期化を
最初のinvokeに持ち越した結果であり、設計通りの挙動。

#### ウォーム時レイテンシ（DBアクセスあり）と現行構成との比較

> **【訂正】この節の当初の記述は誤っていた。** 「Lambdaの方が半分以下に速い」と
> 判断ゲートの決め手として記録していたが、**Lambdaはサーバ側Duration、EC2は
> end-to-endという、単位の異なる値を比較していた**。フェーズ8の本番切替後に
> 同一条件で測り直した結果を以下に記す。当初の結論は成立しない。

`/api/v1/entries`（COUNT + SELECT、180件）で計測。

##### 同一条件（end-to-end、同一計測地点）での比較

| 経路 | 中央値 |
|---|---|
| 切替前EC2（API GW → プロキシLambda → EC2 → TiDB） | 1,328 ms |
| 切替後Lambda（API GW → Lambda → TiDB） | 1,293 ms |

**差は約35ms。誤差の範囲であり、体感できる改善ではない。**

##### 内訳

end-to-endの値には計測地点（日本）からus-east-2までのRTTと、リクエスト毎の
TLSハンドシェイクが含まれる。この分が約540msあり、**両経路が等しく負っている**。

| 区間 | 値 |
|------|-----|
| 計測環境（ネットワーク往復 + TLS） | 約540 ms |
| Lambdaのサーバ側Duration（CloudWatch REPORT） | 554〜778 ms |
| EC2のサーバ側（end-to-endからの逆算） | 約790 ms |

サーバ側だけを見れば改善はあるが（約790ms → 約570ms）、**end-to-endでは
ネットワーク往復が支配的で、利用者から見た差はほぼ無い**。

##### 判断への影響

本移行の主目的はコスト削減（$8.6/月）であり、そこは変わらず達成される。
レイテンシは「改善する」ではなく「悪化しない」が正しい評価。判断ゲートの
結論自体は変わらないが、**根拠として挙げた「半減」は誤り**だった。

##### 教訓

サーバ側の実行時間と、利用者から見たend-to-endのレイテンシは別物であり、
比較するなら計測地点と含まれる区間を揃えなければならない。CloudWatchの
`Duration` はLambda内部の実行時間のみで、API Gatewayの処理もネットワークも
含まない。

#### 接続プール不在のコスト（移行後の最適化テーマ）

同じウォーム状態でも、DBアクセスなし（6 ms）とDBアクセスあり（570 ms）で
2桁の差がある。7.4の通り接続プールが無く、`transaction {}` ごとにTCP+TLS
ハンドシェイクとMySQL認証をクロスリージョン（us-east-2 → us-east-1）で
張り直しているため。`/entries` はCOUNTとSELECTで2トランザクション走るため、
1接続あたり約285msと見積もられる。

**これは現行EC2でも同じコストを払っており、Lambda固有の問題ではない**ので
移行の判断材料からは除外する。一方でLambdaは実行環境が再利用されるため
接続プールが有効に効く。移行後の最適化テーマとして価値が高い。

#### コスト試算

無料枠は月100万リクエスト + 40万GB秒。1769MB（1.73GB）・ウォーム6msで
1リクエストあたり約0.0104 GB秒。**40万GB秒は約3,800万リクエスト相当**にあたり、
コールドスタートを多めに見積もっても無料枠に十分収まる。

#### トレードオフの整理

| 指標 | 評価 |
|---|---|
| **削減額** | ✅ **$8.6/月（年$103）。これが移行の主目的** |
| コスト | ✅ 無料枠内 |
| 運用負荷 | ✅ EC2の死活監視（`ec2-monitoring-checklist.md`）が不要になる |
| ウォーム時レイテンシ | ➖ ほぼ同等（1,328 → 1,293 ms）。**改善ではない**（訂正済み。上記参照） |
| コールドスタート | ⚠️ 唯一の劣化点。影響を受けるのは「しばらくアクセスが無かった後の最初の1リクエスト」のみ |

**判断はコスト削減と運用負荷の解消で決まる。** レイテンシは当初「半減する」と
記録していたが誤りで、正しくは「悪化しない」。案B（Lightsail）はコールドスタートが
無い代わりに削減幅が小さく（$3.5〜5/月が残る）、EC2の運用も続く。
したがってLambdaで進める。

### 7.6 機能検証

- [ ] `/api/v1/health` が成功する
- [ ] 記事一覧・記事詳細の取得
- [ ] サインイン → セッション維持 → サインアウト
- [ ] Google OAuthサインイン（**フェーズ2の成果が効く箇所**）
- [ ] CSRFトークンを要する更新系操作
- [ ] `requestHook` によるVercelデプロイフックの発火

### 7.7 環境変数の完全な一覧

`backend/src/main/resources/application.conf` から抽出した、アプリが読む環境変数の
全18種類。フェーズ9でEC2を削除すると`.env`/`.db-env`が失われるため、ここに記録する。

| 環境変数 | application.confのデフォルト | Lambdaでの扱い |
|---|---|---|
| `DEVELOPMENT` | `true` | `false` を明示 |
| `PORT` | `8080` | `8080`（Lambda Web Adapterの`AWS_LWA_PORT`と一致させる） |
| `VERSION` | `""` | ECRイメージタグ（`var.app_image_tag`）を流用する |
| `MYSQL_DATABASE` | `""` | TiDB接続情報。`sensitive.tfvars`の`mysql_database`から |
| `MYSQL_HOST` | `""` | 同上。`mysql_host`から |
| `MYSQL_PORT` | `3306` | 同上。`mysql_port`（Terraform側のデフォルトは`4000`） |
| `MYSQL_USER` | `""` | 同上。`mysql_user`から |
| `MYSQL_PASSWORD` | `""` | 同上。`mysql_password`から |
| `MYSQL_SSL_MODE` | `DISABLED` | 同上。`mysql_ssl_mode`（Terraform側のデフォルトは`REQUIRED`） |
| `RUN_MIGRATION_ON_STARTUP` | `true` | フェーズ7の計測時は`false`（数値を汚染しないため）。フェーズ8で`true`に変更（8.3） |
| `SESSION_SIGN_KEY` | `""` | `sensitive.tfvars`の`session_sign_key`から。**EC2の`.env`と同一の値でなければ切替時に全ユーザーがログアウトされる** |
| `ADMIN_NAME` | `admin` | `sensitive.tfvars`の`admin_name`から |
| `ADMIN_PASSWORD` | `admin` | `sensitive.tfvars`の`admin_password`から。デフォルトのままだと危険 |
| `OIDC_GOOGLE_CLIENT_ID` | `""` | `sensitive.tfvars`の`oidc_google_client_id`から |
| `OIDC_GOOGLE_CLIENT_SECRET` | `""` | 同上。`oidc_google_client_secret`から |
| `OIDC_GOOGLE_CALLBACK_URL` | `http://localhost:8080/oauth/google/callback` | 同上。`oidc_google_callback_url`から。**検証用のLambda Function URLで試す場合は、そのURL向けのコールバックをGoogle Cloud Console側にも登録する必要がある** |
| `OIDC_GOOGLE_DEFAULT_REDIRECT_URL` | `http://localhost:3000` | 同上。`oidc_google_default_redirect_url`から |
| `VERCEL_DEPLOY_HOOK` | (hooksの`requestTo`既定値) | `sensitive.tfvars`の`vercel_deploy_hook`から |

### 7.8 現在の本番EC2構成の記録

本番EC2の設定はリポジトリにもインフラコードにも存在せず、EC2の箱の中の`.env`と
手書きの`~/docker-compose.yml`にしか存在しなかった。過去にインスタンスを失った際に
OAuth設定を復旧できず、**本番のGoogle OAuthは現在壊れている**
（`OIDC_GOOGLE_*` が未設定で、authorize URLに`client_id`が入らない）。
フェーズ9でEC2を削除すると同じ情報が再び失われるため、ここに記録する。

#### `~/docker-compose.yml`（EC2上。リポジトリの`backend/docker-compose.yml`とは別物）

リポジトリの`backend/docker-compose.yml`は`build:`とローカルMySQLを含む
ローカル開発用であり、本番EC2上のファイルとは異なる。本番の実際の内容:

```yaml
services:
  web:
    image: miyado/kottage:latest
    container_name: kottage
    ports:
      - "8080:8080"
    env_file:
      - .env
      - .db-env
    depends_on:
      - redis
    healthcheck:
      test: ["CMD", "curl", "-f", "http://0.0.0.0:8080/api/v1/health"]
      interval: "5m"
      timeout: "10s"
      retries: 3
  redis:
    image: redis:latest
    container_name: kottage_redis
    restart: always
```

`redis`はアプリから一切参照されていない（フェーズ1で確認済み）ため、t2.nanoの
限られたメモリを無駄に消費しているだけである。**撤去候補**として記録する
（フェーズ9のEC2削除と同時に自然消滅するが、EC2稼働中に単独で撤去してもよい）。

#### 本番がDevelopmentモードで動作していた事実

`DEVELOPMENT`環境変数がEC2の`.env`に設定されていないため、アプリは
`ktor.development = true`（デフォルト）のまま本番稼働していた。この結果:

- `cookie.secure`が付かない（フェーズ2で修正対象と特定した`cookie.secure = false`は
  「本番でも常にfalseだった」ことの帰結でもある）
- CORS許可オリジンが`localhost:3000`のみになり、本来ブラウザ側から拒否されるべき
  設定のまま動いていた

Lambdaでは`DEVELOPMENT=false`を明示することでこれを是正する
（`backend/infra/lambda_app.tf`）。

### 成功条件 / 判断基準

- [ ] 上記すべての機能検証がパスする
- [ ] **コールドスタートが許容範囲内である**
- [ ] 月間コストが無料枠に収まる見込みである

> **判断ゲート**: コールドスタートが許容できない場合、ここで**案B（Lightsail移行、$3.5-5/月）へ切り替える**判断を行う。
> Provisioned Concurrencyの採用は月$4-5かかり削減額を打ち消すため、選択肢に含めない。
> このフェーズまでの成果（フェーズ1〜4）は案Bでも無駄にならない。

---

## フェーズ8: 本番切り替え

**ブランチ**: `feature/phase8-lambda-cutover`
**リスク**: **高**（本番経路の変更）
**依存**: フェーズ7の判断ゲート通過

### タスク

- [x] 本番 `aws_apigatewayv2_integration.kottage` の統合先を `http_proxy` からアプリLambdaへ変更
- [x] **バージョン発行とエイリアス（`live`）を導入する**（下記8.2）
- [x] **イメージの更新をTerraformからCIへ移す**（下記8.1）
- [ ] `terraform apply` 前に `terraform plan` の差分を確認し、変更が統合先のみであることを検証（人間が実施）
- [ ] 適用後、実ブラウザで全機能を確認（人間が実施）
- [x] **EC2とhttp_proxy Lambdaは削除せず稼働させたまま残す**
- [ ] CloudWatch Logsでエラーを監視（適用後、継続的に実施）

実装は `backend/infra/lambda_app.tf`（バージョン発行・エイリアス・API Gateway用の
Lambda権限）、`backend/infra/api_gateway.tf`（統合先の切替）、
`backend/infra/github_oidc.tf`（CI用IAM権限）、`.github/workflows/delivery.yml`
（デプロイ後のLambdaコード更新・バージョン発行・エイリアス切替）を参照。
`terraform apply` は実施済み。マイグレーション実行方式は、起動時に実行する案1に
決定した（下記8.3）。

### 8.1 イメージ更新の主体をCIに移す

フェーズ7時点では `image_uri` をTerraformの変数（`app_image_tag`）で指定しており、
**デプロイのたびに変数を書き換えて `terraform apply` する**運用になっている。
これは実運用に耐えないため、フェーズ8で改める。

#### `latest` 固定にはできない

一見すると `image_uri` を `:latest` にすればTerraformを触らずに済みそうだが、成立しない。

**Lambdaはイメージタグを CreateFunction / UpdateFunctionCode の時点でダイジェストに
解決して固定する。** その後 `latest` に新しいイメージをpushしても、稼働中の関数は
一切変わらない。Terraform側も `image_uri` の文字列が変わらないため差分ゼロで、
`apply` しても何も起きない。

結果として「CIが `latest` をpushしたのにLambdaは古いイメージのまま」という状態になる。
`/api/v1/health` の `version` で**気づくことはできる**が、**直す手段が無い**
（毎回手で `aws lambda update-function-code` を叩くことになる）。ロールバックも同様。

#### 採る形: Terraformは定義、CIはデプロイ

```text
CI: イメージをECRにpush
  → aws lambda update-function-code --image-uri <ecr>:<version>
  → PublishVersion + エイリアス切り替え
```

Terraform側は初期値だけ持ち、以後の更新はCIに委ねる:

```hcl
lifecycle {
  ignore_changes = [image_uri]
}
```

これにより:

- デプロイのたびにTerraformを触らなくてよい
- Lambdaが確実に新しいイメージへ入れ替わる（`latest` では起きない）
- version付きタグなのでECR側からも何が動いているか追える
- ロールバックはエイリアスを前のバージョンに戻すだけで済む

エイリアス切り替えは新規invokeに即座に反映されるため、7.2で述べたマイグレーションとの
組み合わせ（マイグレーション用Lambdaのinvoke → PublishVersion → エイリアス切り替え）で
**窓をマイグレーション実行時間＋数秒に縮められる**。8.1と7.2は同じ仕組みの両面であり、
まとめて実装する。

**実装**: `backend/infra/lambda_app.tf` の `aws_lambda_function.kottage_app` に
`lifecycle { ignore_changes = [image_uri] }` を追加した。CI側は
`.github/workflows/delivery.yml` の `Update kottage_app Lambda function code` 以降の
ステップで `update-function-code` → `wait function-updated` → `publish-version` →
`update-alias` を実行する。対象のIAM権限は `backend/infra/github_oidc.tf` の
`aws_iam_role_policy.github_actions_lambda_deploy`（`aws_iam_role.github_actions_ecr_push`
に追加。kottage_app関数のARNのみに限定）。

### 8.2 バージョン発行とエイリアス（ロールバックの高速化）

`aws_lambda_function.kottage_app` は当初 `publish = false` で `$LATEST` のみを
稼働させていた。`$LATEST` は常に最新のコード/イメージを指す可変のポインタであり、
「1つ前の状態」を指す手段がない。ロールバックのたびに前のイメージへ
`update-function-code` を打ち直す必要があり、この場合CI/CDの外（人間の手作業）で
前のイメージのURIを調べて指定することになる。

これを避けるため、以下を導入した:

- `publish = true` にし、`update-function-code` のたびにイミュータブルな
  バージョン（1, 2, 3, ...）を発行できるようにする
- `aws_lambda_alias.kottage_app_live`（エイリアス名 `live`）を追加し、
  API Gateway（`aws_apigatewayv2_integration.kottage`）はこのエイリアスの
  `invoke_arn` を呼び出すようにする
- エイリアスの起動権限として `aws_lambda_permission.api_gateway_kottage_app` を
  追加した（既存の `aws_lambda_permission.api_gateway` は http_proxy 向けであり
  別物。qualifierに `live` を指定し、エイリアス経由の呼び出しのみを許可する）

この結果、ロールバックは「エイリアス `live` の `function_version` を前の番号に
戻す」だけになり、次の1コマンド（数秒）で完結する。前のイメージがどのURIだったかを
調べ直す必要がない。

```sh
aws lambda update-alias --function-name kottage_app --name live --function-version <前の番号>
```

**Terraformとの競合に注意**: エイリアスの `function_version` はCIが継続的に
書き換える値であり、Terraformの定義値（`aws_lambda_function.kottage_app.version`）
とは別物として扱う必要がある。`aws_lambda_alias.kottage_app_live` にも
`lifecycle { ignore_changes = [function_version] }` を付けているのはこのため。
これが無いと、CIが本番トラフィックを新バージョンへ切り替えた後に誰かが
`terraform apply` を実行した際、エイリアスがTerraform側の古い値（最初にpublishされた
バージョン）に巻き戻され、**意図せず本番が古いコードへロールバックしてしまう**。

### 8.3 マイグレーション実行方式

**決定: 案1（`RUN_MIGRATION_ON_STARTUP=true`）を採る。** `lambda_app.tf` に反映済み。

分離「できる」ようにしたフェーズ3の成果は残る。環境ごとに選べる状態は保たれており、
将来コールドスタートを詰める必要が出たときや、案3のエンドポイント方式が整備された
ときに切り替えられる。以下は判断の根拠として選択肢の比較を残したもの。

#### 問題

`RUN_MIGRATION_ON_STARTUP=false`（フェーズ3・7で導入済み）のまま本番切替を行うと、
Flywayマイグレーションを実行する経路がどこにも無くなる。7.2で「マイグレーション用
LambdaをOIDCでinvokeする」という設計を示したが、**実現手段が詰まっている**。

Lambdaの実行モデルは「ランタイムAPIに応答し続けるプロセス」を前提としており、
`kottage migrate`（フェーズ3で追加したCLIサブコマンド）のように「実行して終了する」
プロセスはそのままでは動かない。実際にフェーズ7の検証中、アプリの起動に失敗した際
`Runtime exited with error: exit status 1` という形でこの制約を確認している
（ハンドラを one-shot で終了するプロセスにすると、Lambdaランタイムが
「ハンドラを呼ぶ前にプロセスが死んだ」と解釈してエラーになる）。

#### 選択肢

##### 案1: `RUN_MIGRATION_ON_STARTUP=true` に戻す（**採用**）

フェーズ3以前の挙動に戻し、コールドスタート毎にFlywayを実行させる。

- メリット: 最も単純。実装済みのコードパスをそのまま使える。実測でコールドスタートは
  6.0秒であり、Flywayの実行(数百ms程度)が相対的に小さい。Flywayは
  `flyway_schema_history` テーブルでロックを取るため、複数コールドスタートが
  同時に発生してもマイグレーションが二重適用される心配はない
- デメリット・確認事項: フェーズ3で「マイグレーションを起動時処理から分離する」と
  決めた判断を部分的に覆す。コールドスタート毎に(何もマイグレーションが無くても)
  Flywayのメタデータ確認クエリが走り、DBへの往復が増える。マイグレーション失敗時、
  アプリ全体が起動不能になる(フェーズ3以前と同じリスクが復活する)

##### 案2: マイグレーション専用Lambda(同一イメージ、`image_config.command`上書き)

同じECRイメージを使い、Lambda関数定義側で `image_config.command` を
`["migrate"]` 等に上書きして「migrateだけ実行するLambda」を別関数として作る。

- メリット: イメージのビルド・pushは1本で済む(アプリ用イメージを流用)。
  関数を分ければIAMロールもマイグレーション専用に絞れる
- デメリット・確認事項: **Lambdaランタイムとの整合が未確認。**
  `image_config.command` の上書きは、DockerイメージのENTRYPOINT/CMDで起動する
  対象を変えるものであり、Lambdaランタイムインターフェース(RIC: Runtime
  Interface Client、またはLambda Web Adapterのようなカスタムランタイム経由)が
  期待する「ハンドラを繰り返し呼び出せるプロセス」という契約とは別次元の話である。
  現在のイメージはLambda Web Adapterを使い、Ktorサーバーを `0.0.0.0:8080` で
  起動し続けるプロセスをRIEが待ち受ける構成になっている。`command` を
  `["migrate"]` に差し替えた場合、`kottage migrate` は処理が終わり次第
  プロセスが終了するため、フェーズ7で確認した `Runtime exited with error` と
  同じ状態になる可能性が高い。**LWAを経由しない別のENTRYPOINT(Lambda Custom
  Runtime向けのbootstrapを介して1回だけハンドラを実行し正常終了する形)を
  別途用意する必要があるかどうか、実機で検証していない**

##### 案3: アプリに認証付き内部エンドポイントを追加(例: `/internal/migrate`)

アプリLambda自身に、マイグレーションを実行するHTTPエンドポイントを追加し、
CIがデプロイ後にそれを叩く。

- メリット: 新しいLambda関数やIAMロールが不要。既存のアプリLambda・エイリアス
  経由の呼び出しの仕組み(8.2)をそのまま使える
- デメリット・確認事項: アプリのKotlinコードに変更が必要(本タスクのスコープ外、
  別タスクが並行してOAuth関連ファイルを触っているため今回は着手していない)。
  エンドポイントの認証方式の設計が要る(Basic認証の使い回しか、専用トークンか)。
  実行中に他のリクエストを受け付け続けるプロセス内でFlywayを走らせることになり、
  Flywayのロック待ちで通常のAPIリクエストのレイテンシに影響しないか確認が要る。
  誤って公開されるとDBスキーマを書き換えられる攻撃面になるため、CORS・認証・
  IP制限のいずれかで確実に塞ぐ必要がある

##### 案4: その他(参考)

例: GitHub Actionsのランナーから直接TiDBへ接続し、Flyway CLIをCI上で実行する
(Lambdaを経由しない)。

- メリット: Lambdaの実行モデルの制約を完全に回避できる。ローカルの
  `./gradlew` 実行や既存のFlyway設定をほぼそのまま使える
- デメリット・確認事項: TiDBへの到達性をCIランナー(GitHub Actions)から
  インターネット経由で確保する必要がある。DB認証情報をCI側(GitHub Secrets)に
  置くことになり、7.2で「Lambda経由にすることでGitHub SecretsにDB認証情報を
  置かずに済む」としたメリットを失う。TiDB Serverless側でGitHub Actionsの
  IPレンジからの接続を許可する設計が必要

#### 特記事項

- 案1は実装コストがゼロに近い（環境変数を1つ変えるだけ）が、フェーズ3の設計判断を
  後退させる点を人間が許容できるかどうかが論点になる
- 案2は「イメージ1本を使い回せる」という魅力があるが、**Lambdaランタイムインター
  フェースとの整合が机上の検討に留まっており、実機検証が必須**。検証せずに採用すると
  フェーズ7で発生した`Runtime exited with error`と同じ理由で本番マイグレーションが
  機能しないリスクがある
- 案3はアプリコード変更が必要なため、Kotlinコードに触るタイミング（OAuth関連の
  並行作業が終わった後）を見計らう必要がある
- どの案を採るにせよ、**フェーズ8の本番切替（`terraform apply` によるAPI Gateway統合先
  変更）より前に決定し、動作確認を済ませておくこと**。切替後に初めてスキーマ変更が
  必要になった時点で詰むと、切替を戻す（8.4のロールバック）以外に選択肢が無くなる

### 成功条件

- [ ] `kottage.miyado.dev` 経由で全機能が動作する
- [ ] フロントエンド（Vercel）からのCORSリクエストが成功する
- [ ] エラー率がゼロである

### 8.4 ロールバック手順

エイリアス方式の導入により、ロールバック手段は**2段階**になった。事象に応じて
使い分ける。

#### 手段A: 統合先を `http_proxy` に戻す（経路そのものを疑う場合）

API Gateway統合（`aws_apigatewayv2_integration.kottage`）が向くLambda自体を
疑わしいと判断した場合（例: Lambda環境固有の障害、`vpc_config`なし構成に起因する
接続問題、コールドスタートの許容範囲超過など）に使う。

```text
1. integration_uri を module.lambda_http_proxy.lambda_invoke_arn に戻す
2. terraform plan で差分が integration_uri のみであることを確認する
3. terraform apply
```

所要1〜2分。EC2とhttp_proxy Lambdaは稼働し続けているため即座に復旧できる。
**アプリLambdaのバージョン・エイリアスの状態には触れない**ため、この手段だけでは
アプリコード自体の不具合（EC2側にも同じイメージ・同じコードがデプロイされていれば
EC2側でも再現する類の不具合）は解決しない。

#### 手段B: エイリアスを前のバージョンに戻す（アプリコード自体を疑う場合）

直近のデプロイ（CIによる `update-function-code` → `publish-version` →
`update-alias`）で入れたコード自体に不具合があると判断した場合に使う。
**`terraform apply` を介さない**ため、より高速。

```sh
# 現在のエイリアスが指しているバージョンを確認
aws lambda get-alias --function-name kottage_app --name live

# 1つ前の正常だったバージョンへ戻す
aws lambda update-alias \
  --function-name kottage_app \
  --name live \
  --function-version <直前の正常なバージョン番号>
```

所要は数秒〜1分。API Gatewayの統合先（アプリLambdaのエイリアス）自体は
変更しないため、`terraform apply` が不要で最も速い。

#### 使い分けの目安

| 症状 | 手段 |
|---|---|
| 直近のデプロイ以降に発生した5xx・機能不全（アプリコード起因が疑わしい） | B（エイリアスを戻す） |
| デプロイのタイミングと無関係に発生する障害、Lambda環境固有の問題（コールドスタート・非VPC構成起因の接続問題等） | A（http_proxyへ戻す） |
| Bで解決しない、またはLambda自体（コールドスタート等）が原因と判明した | A（http_proxyへ戻す） |

いずれの手段も**EC2とhttp_proxy Lambdaを削除しない**という本フェーズの前提があって
初めて成立する（フェーズ9で撤去した後はAが使えなくなる）。

### 監視期間

**最低1週間**は現状を維持して安定性を確認する。TiDB移行時と同じ方針。

---

## フェーズ9: EC2/EIP撤去

**ブランチ**: `feature/phase9-lambda-teardown`
**リスク**: 中（Terraformで再作成可能だが実質不可逆）
**依存**: フェーズ8の監視期間完了

**このフェーズで初めてpublic IPv4の課金が停止する。**

### タスク

#### Terraform（削除対象）

- [x] `aws_instance.kottage`（`ec2.tf` ごと削除）
- [x] `aws_eip.kottage`, `aws_eip_association.kottage`（`ec2.tf` ごと削除）
- [x] `aws_key_pair.kottage`（`ec2.tf` ごと削除）
- [x] `aws_security_group.ec2_instance`, `aws_security_group.ec2_instance_ssh`（`security_group.tf` ごと削除）
- [x] `module.lambda_http_proxy`（および `aws_lambda_permission.api_gateway` の関連定義）
      — `lambda.tf` を削除し、モジュール本体（`modules/lambda-functions/http-proxy/`）も
      呼び出し元が無くなるため合わせて削除した
- [x] `aws_apigatewayv2_vpc_link.kottage`（未使用）— `api_gateway.tf` から該当ブロックのみ削除
- [x] `aws_security_group.api_gateway`（`security_group.tf` ごと削除）
- [x] VPC関連（`aws_vpc`, `aws_subnet.public`, `aws_internet_gateway`, `aws_route_table`, `aws_main_route_table_association`）
      — **VPC内に他のリソースが残っていないことを事前に確認する**（確認根拠は下記「VPCを空にできることの確認」参照）
- [x] 未使用の `db.tf` / `security_group.tf` のコメントアウト済みブロックとバックアップファイルも整理する
      — `db.tf`（RDSの残骸、コメントのみ）を削除。`security_group.tf` 冒頭のコメントアウト済み
      RDS用SG定義も、ファイルごと削除したため合わせて消えた。`*.backup_*` ファイルは
      調査時点で本ブランチに存在しなかった（`db.tf` 内のコメントが `db.tf.backup_20251204_191743`
      に言及しているが、当該ファイルは既に存在せず、リポジトリには残っていなかった）
- [x] （追加）これらの削除で参照されなくなった変数 `kottage_port` / `db_user` / `db_password`
      を `variables.tf` から削除（未使用変数の残存はterraform validateでは検出されないが、
      同フェーズの目的である「死んだ定義の整理」に含めた）
- [x] （追加）`lambda_app.tf` と `api_gateway.tf` に残っていた、削除したリソースへの
      コメント上の参照（`module.lambda_http_proxy` へのロールバック手順の言及など）を
      実態に合わせて修正

##### VPCを空にできることの確認

Terraform構成全体（`backend/infra/**/*.tf`）を `aws_vpc.kottage_vpc.id` /
`var.vpc_id` の参照元でgrepし、削除前に以下がVPCの中身の全てであることを確認した。

- `aws_subnet.public`（本フェーズで削除）
- `aws_instance.kottage`（本フェーズで削除、subnetに配置）
- `module.lambda_http_proxy` 内の `aws_lambda_function.http_proxy`（`vpc_config` でVPCに接続、本フェーズで削除）
- `aws_security_group.ec2_instance` / `ec2_instance_ssh` / `api_gateway` / `http_proxy`（いずれも本フェーズで削除）
- `aws_apigatewayv2_vpc_link.kottage`（本フェーズで削除）

アプリLambda（`aws_lambda_function.kottage_app`, `lambda_app.tf`）は `vpc_config` ブロックを
一切持たない非VPC構成であり、上記のいずれにも依存しない。上記5点をすべて削除した後、
`terraform validate` が成功することも確認済みであり、VPC自体を削除してもTerraform構成上
孤立する参照は残らない。

#### CI

- [x] `delivery.yml` からDocker Hubへのpushを削除（`docker/login-action` のログインステップと
      amd64イメージをDocker Hubへpushするステップを削除）
- [ ] GitHub Secretsの `DOCKER_USERNAME` / `DOCKER_PASSWORD` を削除（**人間が実施**。詳細下記）
- [x] `docker-compose.yml` は本番用途を終えローカル開発専用になることを明記
      （`backend/docker-compose.yml` の先頭にコメントを追加）

##### QEMUの要否について

`delivery.yml` の `docker/setup-qemu-action` は削除しなかった。amd64のGitHub Actions
ランナー上でarm64（Lambda/Graviton向け）イメージをビルドするのは引き続きクロスビルドであり、
buildxが非ネイティブアーキテクチャの命令をエミュレートするために `binfmt_misc` 経由の
QEMUを要求する。amd64向けpushが無くなり単一プラットフォーム（arm64のみ）のビルドになっても、
ランナーのネイティブアーキテクチャ（amd64）と異なる限りQEMUは必要であり、削除できない。

#### 運用

- [ ] `ec2-monitoring-checklist.md` を「EC2廃止により不要」として整理またはアーカイブ
      — 調査の結果、このファイルは**Gitで追跡されていない**（`git status` 上も、
      本ブランチが分岐した `feature/phase8-lambda-cutover` 時点のツリーにも存在しない）。
      Terraformやコミット履歴で削除できるものではなく、ローカルの作業ファイルと見られる。
      追跡されていないため本PRでは何もしていない。人間がローカルの当該ファイルを
      直接削除するか、内容を確認の上で判断すること
- [ ] SSH秘密鍵の廃棄（**人間が実施**。`aws_key_pair.kottage` の公開鍵に対応する秘密鍵の
      保管場所を確認し、EC2削除後に廃棄すること）

### 成功条件

- [x] `terraform apply` が成功する（EC2とEIPが撤去されていることを2027-01-01に確認）
- [x] `aws ec2 describe-instances` で対象インスタンスが存在しない（2027-01-01に確認）
- [x] `aws ec2 describe-addresses` でEIPが存在しない（2027-01-01に確認）
- [ ] `kottage.miyado.dev` の全機能が引き続き動作する（**人間が実施**）
- [x] **翌月の請求でEC2・EIP・EBSの項目が消えていることを確認する**（2026-07-26から8月末まで$0であることを2027-01-01に確認）

### 判断保留の項目（フェーズ9の削除対象に含めなかったもの）

以下はTerraform stateに存在するが、フェーズ9の削除対象として自明でないため、
削除せずに調査結果と推奨のみをここに記録する。**削除するかどうかは人間が判断すること。**

#### `aws_iam_role.kottage_task` / `aws_iam_role_policy.log` / `aws_iam_role_policy.ecs_execution_role`（`iam.tf`）

- `aws_iam_role.kottage_task` の `assume_role_policy` は `ecs-tasks.amazonaws.com` を
  Principalとしており、ECS（Fargate/EC2起動タイプ）のタスクロール/実行ロール向けの定義である
- 現在のTerraform構成全体を `kottage_task` / ECS / Fargate でgrepしても、これら3リソース
  以外に参照は無い。`aws_ecs_cluster` / `aws_ecs_service` / `aws_ecs_task_definition` は
  構成のどこにも存在せず、このロールを実際にアタッチする先が無い
- **推奨**: ECS移行前の設計の残骸であり、現行構成（EC2 → Lambda）では使われていない
  未使用リソースである可能性が高い。ただし「本当に未使用か」はTerraform state・
  実際のAWSリソース（アタッチされたポリシーの利用履歴、IAM Access Analyzer等）側からも
  裏取りが必要であり、コード上の不参照だけでは削除の十分条件にならないため、フェーズ9の
  削除対象には含めなかった。別PRとして、IAMの実利用履歴を確認した上で削除を検討することを推奨する

#### `aws_s3_bucket.log`（`kottage-log`）/ `aws_s3_bucket_acl.log` / `aws_s3_bucket_policy.allow_access_from_alb`（`storage.tf`）

- バケットポリシーはALB（Application Load Balancer）のアクセスログ配信用の定型ポリシー
  （ELBサービスアカウント `033677994240` へのPutObject許可等）だが、現在の構成にALBは存在しない
- `modules/lambda-functions/kottage-log/` に、このバケットへのS3イベント通知をトリガーに
  ALBログを解析してSlack通知するLambdaモジュールが存在するが、**このモジュールはルートの
  `module` ブロックからどこからも呼び出されていない**（`grep -rn "^module" backend/infra/*.tf`
  で確認）。つまりこのバケットと紐づくログ処理パイプラインは現在のTerraform構成上は
  死んでいる可能性が高い
- `force_destroy = false` のため、バケット内にオブジェクトが残っていれば `terraform destroy`
  はエラーで失敗する（安全側に倒れている）。裏を返すと、削除するには先にオブジェクトを
  空にする作業が必要であり、**中身を確認せずに空にすると過去のALBログが失われる**
- **推奨**: (1) バケット内に実際にオブジェクトが残っているか（`aws s3 ls s3://kottage-log --recursive`
  等）を確認する、(2) 残っている場合はアーカイブ（Glacierへのエクスポート等）の要否を判断する、
  (3) `modules/lambda-functions/kottage-log/` が本当にどこからも呼ばれていないかも合わせて
  確認し、死んでいるなら合わせて削除する、という3点を別PRで実施することを推奨する。
  フェーズ9はEC2/EIP撤去が主目的でありデータ消失を伴う判断を含めるべきではないため、
  今回の削除対象には含めなかった

### apply前の安全確認手順（重要）

このプロジェクトは過去に一度、EC2インスタンスを失った際にOAuth設定を復旧できず、
本番のGoogle OAuthが長期間壊れたままになっていた（7.8節参照。フェーズ7-8の検証中に
発覚した）。フェーズ9はEIPを解放する不可逆に近い操作であり、同じ失敗を繰り返さないために、
`terraform apply` を実行する前に人間が必ず以下を行うこと。

1. **EC2上の設定ファイルの退避**
   - EC2にSSHし、`~/.env` と `~/docker-compose.yml`（7.8節に記録した本番の実際の内容）の
     中身をコピーして安全な場所（パスワードマネージャ等。リポジトリにはコミットしないこと）に
     保管する。EC2削除後はこれらのファイルへ二度とアクセスできない
   - 特に `SESSION_SIGN_KEY` と `OIDC_GOOGLE_*` 系（7.7節・7.8節参照。現状 `OIDC_GOOGLE_*` は
     未設定でOAuthが壊れている旨が既に記録されている）が失われていないか確認する

2. **`sensitive.tfvars` の完全性チェック**
   - 7.7節「環境変数の完全な一覧」の表と `sensitive.tfvars` の変数を1行ずつ突き合わせ、
     全ての値（特に `session_sign_key`, `mysql_*`, `oidc_google_*`, `admin_*`,
     `vercel_deploy_hook`）が空でないことを確認する
   - `session_sign_key` はEC2の `.env` の値と完全に一致している必要がある
     （フェーズ8切替時に既に一致させているはずだが、フェーズ9でEC2実体を消す前に
     もう一度突き合わせる）

3. **Lambda安定稼働の確認期間**
   - フェーズ8切替後、**最低1週間**は現行の稼働（http_proxy経由への切り戻しが可能な状態）を
     維持し、CloudWatch Logsでのエラー監視・実ブラウザでの機能確認を行った上で
     フェーズ9に着手する（「監視期間」節を参照）

4. **ロールバックが不可能になる境界を明示する**
   - **EIP（`aws_eip.kottage`）を解放すると、同じIPアドレスを再取得することはできない**。
     DNSやどこかにこのIPをハードコードした設定が残っていないか、apply前に確認すること
   - `terraform apply` でEC2を再作成すること自体は可能だが、(a) 新しいEIP・新しいpublic IPに
     なる、(b) AMI (`ami-0741dc526e1106ae5`) が将来的にリージョンから廃止されると同じAMIで
     再作成できなくなる可能性がある、(c) 1.のファイル退避を怠っていた場合は `.env` /
     `docker-compose.yml` の内容そのものが失われ復元できない、という3点で
     「作り直せるが元通りにはならない」ことを理解した上でapplyすること
   - 本フェーズのapply後、フェーズ8の手段A（統合先をhttp_proxyへ戻すロールバック）は
     使えなくなる。フェーズ9以降のロールバックは「EC2を再作成し統合先を戻す」（30分〜1時間、
     上記「リスクとロールバック戦略」表を参照）のみになる

---

## リスクとロールバック戦略

### フェーズ別のロールバック

| フェーズ | ロールバック手段 | 所要時間 |
|---------|----------------|---------|
| 1〜4, 6 | PRのrevert。EC2に再デプロイ | 10分 |
| 2 | 同上。ただし署名鍵の扱いに注意（セッションは失効する） | 10分 |
| 5 | 追加のみのため実質不要 | - |
| 7 | 本番に影響しないため不要 | - |
| 8 | 手段A: 統合先をhttp_proxyに戻す（1〜2分）／ 手段B: エイリアスを前バージョンへ戻す（数秒〜1分、`terraform apply`不要）。使い分けは8.4を参照 | 数秒〜2分 |
| 9 | `terraform apply` でEC2を再作成し、統合先を戻す | 30分〜1時間 |

### 想定される問題と対応

#### コールドスタートが遅い
- フェーズ7の判断ゲートで検出する
- メモリ増加（1769MBで1 vCPU相当）で改善する場合がある
- 改善しない場合は案B（Lightsail）へ方針転換する

#### OAuthサインインが失敗する
- フェーズ2の本番EC2検証で先に検出できる設計にしている
- state署名の検証ロジックと有効期限を確認する

#### 数分放置後の最初のリクエストがDB接続エラーになる
- フェーズ7.4で調査済み: 現状HikariCP等のプーリングを使っておらず、Exposedの
  `Database.connect()` はtransactionのたびに素のJDBC接続を張り直すため、
  freeze中に切断された古い接続を掴んで失敗するという故障モードは原理的に起きない
- 実際に発生した場合は、想定外の場所でコネクションが使い回されていないか
  （例: Flyway側やドライバの内部キャッシュ）を疑って調査する

#### cookieが送信されない
- `SameSite=Strict` と `secure` フラグの組み合わせを確認する
- 現状 `cookie.secure = false` だが、API Gateway経由ではブラウザ側はHTTPSになるため `true` への変更が本来は正しい
- ただしこれは挙動変更を伴うため、フェーズ2のレビューで判断する

---

**最終更新**: 2026-07-25
**作成者**: 黒川
