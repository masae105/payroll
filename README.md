# 給与計算・勤怠管理システム

[![CI](https://github.com/masae105/payroll/actions/workflows/ci.yml/badge.svg)](https://github.com/masae105/payroll/actions/workflows/ci.yml)

勤怠の登録から給与計算、月次確定までを扱う Web アプリケーションです。
**Java 21 / Spring Boot / PostgreSQL** で構築し、データアクセスには `JdbcClient` を使用しています。

金額計算の正確さ、確定データの保護、操作の追跡可能性といった、業務システムで必要になる点を重視して設計しました。

## 主な機能

| 機能 | 内容 |
|---|---|
| 給与計算 | 月次一括計算、控除内訳付きの明細表示、CSV出力 |
| 勤怠管理 | 登録・編集・削除、月別／従業員別の一覧と集計 |
| 従業員マスタ | 一覧・新規登録・編集（氏名、時給） |
| 月次確定ロック | 確定した月の再計算と勤怠変更を禁止 |
| 操作履歴 | 監査ログの記録と表示 |
| UI | 4画面のサイドバー切り替え、KPIサマリーカード、スマホ幅対応 |

## 設計・工夫したポイント

### 1. 丸め誤差を防ぐ金額計算

金額は `BigDecimal` で扱い、`RoundingMode.DOWN`（1円未満切り捨て）で丸めます。
総支給額は、手当ごとに割り算せず、**「分 × 割増率」をすべて合計してから最後に60で割ります**。

```text
総支給額 = floor( 時給 × (通常分 + 1.25 × 残業分 + 0.25 × 深夜分) ÷ 60 )
```

たとえば時給1,000円・通常500分・深夜100分の場合、項目ごとに割ると端数が失われて 8,749円になりますが、この方式では正しく 8,750円になります。

控除は項目ごとに切り捨ててから合計し、一覧と明細で同じ処理を使うため、金額が一致します。

### 2. 入力検証と統一エラーレスポンス

- `jakarta.validation`（`@NotNull` / `@Min` / `@Max` など）で入力値を検証
- `@AssertTrue` で「通常勤務 + 残業 ≦ 1,440分」の相関チェック（深夜分は重複する時間帯のため合算しない）
- `GlobalExceptionHandler`（`@RestControllerAdvice`）で全APIのエラー形式を統一

```json
{ "status": 409, "error": "Conflict", "message": "2026-12 は確定済みのため変更できません。" }
```

| ステータス | 用途 |
|---|---|
| 400 | 入力値・形式の不正 |
| 404 | 対象データがない |
| 409 | 業務ルール違反（確定済み月の変更など） |
| 500 | 想定外のエラー（詳細はサーバーログのみに出力） |

### 3. 月次確定ロック

月ごとに `PayrollStatus`（`DRAFT` / `CONFIRMED`）を持ちます。
再計算・勤怠変更・確定の各処理は、`@Transactional` 内で対象月の行を `SELECT ... FOR UPDATE` してから状態を確認します。
これにより、確定処理と勤怠変更が同時に実行されても、確定後にデータが書き換わることを防ぎます。

### 4. 時給スナップショット

給与計算時の時給を `payrolls.base_hourly_wage` に保存します。
確定後に従業員の時給を変更しても、確定済みの月の明細は計算時点の時給で表示されます。

### 5. 監査ログ

登録・編集・削除・計算・確定の操作を `audit_logs` に記録します。
記録処理は `Propagation.MANDATORY` で**操作本体と同じトランザクション**に参加させるため、「操作は成功したがログがない」「失敗した操作のログが残る」という不整合が起きません。

### 6. CSVインジェクション対策

氏名は自由入力のため、CSV出力時に `=` `+` `-` `@` で始まる値の先頭へ `'` を付けて数式として解釈されないようにし、引用符は二重化しています。

## 技術スタック

| 分類 | 技術 |
|---|---|
| 言語 | Java 21 |
| フレームワーク | Spring Boot 4.2（Web MVC / JDBC / Validation） |
| データアクセス | `JdbcClient`（SQL を明示的に記述） |
| データベース | PostgreSQL |
| フロントエンド | HTML / CSS / JavaScript（ライブラリ不使用） |
| ビルド | Gradle |
| テスト / CI | JUnit 5、Mockito、GitHub Actions |

## ディレクトリ構成

```text
.
├── .github/workflows/ci.yml      # テストの自動実行
├── docs/screenshots/             # 画面キャプチャ
├── src/main/java/com/example/payroll/
│   ├── controller/               # REST API
│   ├── service/                  # 業務ロジック・トランザクション境界
│   ├── repository/               # SQL（JdbcClient）
│   ├── dto/                      # リクエスト／レスポンス、Enum
│   └── exception/                # 例外と統一エラーハンドリング
├── src/main/resources/
│   ├── static/index.html         # 画面
│   ├── application.yml
│   ├── schema.sql / data.sql     # テーブル定義・サンプルデータ
│   └── reset-schema.sql          # 起動時の初期化（開発用）
├── src/test/java/                # テスト
└── API_DOCUMENTATION.md
```

## ローカル起動手順

### 前提

- JDK 21
- PostgreSQL（`localhost:5432`）

### 1. データベースを作成

```powershell
psql -U postgres -c "CREATE DATABASE payroll;"
```

接続情報の初期値はユーザー `postgres`／パスワード `postgres` です（ローカル開発用）。
異なる場合は、環境変数 `SPRING_DATASOURCE_USERNAME` / `SPRING_DATASOURCE_PASSWORD` で上書きできます。

### 2. 起動

```powershell
.\gradlew.bat bootRun     # Windows
./gradlew bootRun         # macOS / Linux
```

ブラウザで <http://localhost:8080> を開きます。サンプルデータは 2026-12 分です。

> [!WARNING]
> 開発用の設定として、**起動のたびに全テーブルを削除して作り直します**。専用のデータベースを使ってください。
> データを保持するには、`application.yml` の `schema-locations` から `classpath:reset-schema.sql` を外します。

## テスト

```powershell
.\gradlew.bat test        # Windows
./gradlew test            # macOS / Linux
```

**結果：43件中 42件成功、1件スキップ**

- 成功した42件はデータベース不要で、給与計算・月次確定・各APIの検証とエラー応答を確認します。
- スキップする1件はDB接続テスト（`PayrollApplicationTests`）です。SQLの実行はこの42件では検証していません。

DB接続テストも実行する場合は、次のようにします（**接続先の全テーブルが初期化されます**）。

```powershell
$env:PAYROLL_DB_TESTS = "true"
.\gradlew.bat test
```

`main` ブランチへの push と pull request では、GitHub Actions が自動でテストを実行します。

## API

一覧と仕様は [API_DOCUMENTATION.md](./API_DOCUMENTATION.md) を参照してください。

## スクリーンショット

<!--
docs/screenshots/ に画像を置き、下の行をコメントの外へ移動してください。

![給与計算](docs/screenshots/payroll.png)
![勤怠管理](docs/screenshots/attendance.png)
![従業員マスタ](docs/screenshots/employee.png)
![操作履歴](docs/screenshots/audit-log.png)
-->

_準備中_

## 制限事項と今後の課題

学習・ポートフォリオ目的のアプリケーションであり、実際の給与支払いには使用できません。

- 控除は固定料率による簡易計算で、実際の社会保険料・税額の算定方法とは異なります
- 認証・認可がないため、監査ログに操作者は記録されません
- 実DBを使った自動テストは起動確認のみです（Testcontainers 等の導入が今後の課題）
