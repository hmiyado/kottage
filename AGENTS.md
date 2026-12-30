# AGENTS.md

kottage は個人ブログのモノレポ。このファイルはエージェント向けの入口で、詳細は各ディレクトリの `AGENTS.md` にある。

## 作業する場所と読む文書

| 場所 | 内容 | 先に読むもの |
|---|---|---|
| `backend/` | Kotlin / Ktor の API サーバー | `backend/AGENTS.md` |
| `backend/infra/` | AWS の Terraform 定義 | `backend/AGENTS.md` |
| `frontend/` | Next.js の画面 | `frontend/AGENTS.md` |
| `api-spec/` | OpenAPI 定義。backend と frontend の両方がここからコードを生成する | 下の「API を変えるとき」 |
| `docs/projects/` | 過去の移行プロジェクトの計画と記録 | 現在の構成を知る根拠にはせず、コードと Terraform を確かめる |

## 変更後の確認

変更した側だけを確かめればよい。`api-spec/` を変えたときは両方を確かめる。

```sh
# backend（test は起動中の DB とサーバーが要る。手順は .github/workflows/ci.yml の backend_test）
cd backend && ./gradlew ktlintCheck
cd backend && ./gradlew test

# frontend
pnpm install --frozen-lockfile
cd frontend && pnpm lint
cd frontend && CI=true pnpm test
cd frontend && pnpm build
```

## API を変えるとき

1. `api-spec/` を直す。
2. `cd frontend && pnpm regenerate-client` でクライアントを作り直し、生成結果も一緒にコミットする。CI が差分の有無を検査する。
3. backend 側のコードは Gradle のビルド時に生成される。

生成先の `frontend/src/repository/openapi/generated/` は手で編集しない。

## 守ること

- 適用済みの Flyway マイグレーション（`backend/src/main/resources/db/migration/`）は書き換えず、次の番号のファイルを足す。
- `terraform apply` は人間が行う。エージェントは定義の変更までとする。
- `sensitive.tfvars`、`terraform.tfstate`、`.env`、`.db-env` は秘密情報を含みうるため、読まず、コミットもしない。
- ツールのバージョンは `mise.toml`、`package.json`、`backend/gradle/libs.versions.toml` を見る。文書には書き写さない。
