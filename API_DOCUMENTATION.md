# 🎯 給与計算ツール - 拡張 API ドキュメント

## 📋 新規実装 API 一覧（4 つの新機能）

---

### **機能1️⃣: 従業員名付き給与計算結果の返却**

#### `POST /api/payrolls/calculate?month=YYYY-MM`

**説明**: 月次給与を計算し、従業員名を含めて返す

**リクエスト**:
```bash
curl -X POST "http://localhost:8080/api/payrolls/calculate?month=2026-12"
```

**レスポンス (200 OK)**:
```json
[
  {
    "employeeId": 1,
    "employeeName": "山田 太郎",
    "targetMonth": "2026-12",
    "grossPay": 63375,
    "totalDeduction": 10518,
    "netPay": 52857,
    "calculatedAt": "2026-12-31T12:00:00"
  },
  {
    "employeeId": 2,
    "employeeName": "佐藤 花子",
    "targetMonth": "2026-12",
    "grossPay": 76500,
    "totalDeduction": 12698,
    "netPay": 63802,
    "calculatedAt": "2026-12-31T12:00:00"
  }
]
```

**ポイント**:
- ✅ `employeeName` を追加
- ✅ すべての金額は `BigDecimal.setScale(0, RoundingMode.DOWN)` で整数化

---

### **機能2️⃣: 給与計算履歴参照 API**

#### `GET /api/payrolls?month=YYYY-MM`

**説明**: payrolls テーブルに保存されている計算済みの給与を従業員名付きで返す（再計算なし）

**リクエスト**:
```bash
curl -X GET "http://localhost:8080/api/payrolls?month=2026-12"
```

**レスポンス (200 OK)**:
```json
[
  {
    "employeeId": 1,
    "employeeName": "山田 太郎",
    "targetMonth": "2026-12",
    "grossPay": 63375,
    "totalDeduction": 10518,
    "netPay": 52857,
    "calculatedAt": "2026-12-31T12:00:00"
  },
  {
    "employeeId": 2,
    "employeeName": "佐藤 花子",
    "targetMonth": "2026-12",
    "grossPay": 76500,
    "totalDeduction": 12698,
    "netPay": 63802,
    "calculatedAt": "2026-12-31T12:00:00"
  }
]
```

**ポイント**:
- ⚠️ **POST /calculate と異なり、再計算を実行しない**
- DB に保存済みのデータを返すだけ

---

### **機能3️⃣: 従業員一覧取得 API**

#### `GET /api/employees`

**説明**: すべての従業員を返す（勤怠入力画面のプルダウン用）

**リクエスト**:
```bash
curl -X GET "http://localhost:8080/api/employees"
```

**レスポンス (200 OK)**:
```json
[
  {
    "id": 1,
    "name": "山田 太郎",
    "baseHourlyWage": 1500.00
  },
  {
    "id": 2,
    "name": "佐藤 花子",
    "baseHourlyWage": 1800.00
  }
]
```

**ポイント**:
- 従業員マスタから全件取得
- UI のドロップダウンで使用

---

### **機能4️⃣: 勤怠データ登録 API**

#### `POST /api/attendances`

**説明**: 勤怠データを UPSERT（新規挿入または更新）

**リクエスト**:
```bash
curl -X POST "http://localhost:8080/api/attendances" \
  -H "Content-Type: application/json" \
  -d '{
    "employeeId": 1,
    "workDate": "2026-12-15",
    "workMinutes": 480,
    "overtimeMinutes": 120,
    "nightMinutes": 0
  }'
```

**リクエストボディ**:
```json
{
  "employeeId": 1,                    // 必須、> 0
  "workDate": "2026-12-15",           // 必須
  "workMinutes": 480,                 // 必須、>= 0
  "overtimeMinutes": 120,             // 必須、>= 0
  "nightMinutes": 0                   // 必須、>= 0
}
```

**レスポンス (200 OK)**:
```json
{
  "message": "勤怠データが登録されました。"
}
```

**レスポンス (400 Bad Request)**:
```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "通常勤務分は0以上の値を指定してください。"
}
```

**バリデーション**:
- ✅ employeeId: 必須、> 0、従業員が存在すること
- ✅ workDate: 必須
- ✅ workMinutes: 必須、0〜1440
- ✅ overtimeMinutes: 必須、0〜1440
- ✅ nightMinutes: 必須、0〜1440

**DB 動作**:
- 新規: INSERT
- 既存（同じ employee_id + work_date）: UPDATE

---

### **機能5️⃣: 給与明細の内訳データ API**

#### `GET /api/payrolls/{employeeId}/detail?month=YYYY-MM`

**説明**: 給与計算の根拠となる詳細データを返す

**リクエスト**:
```bash
curl -X GET "http://localhost:8080/api/payrolls/1/detail?month=2026-12"
```

**レスポンス (200 OK)**:
```json
{
  "employeeId": 1,
  "employeeName": "山田 太郎",
  "targetMonth": "2026-12",
  "baseHourlyWage": 1500.00,
  "totalWorkMinutes": 2340,           // 480+480+480+420+480
  "totalOvertimeMinutes": 150,        // 60+90
  "totalNightMinutes": 30,
  "basePay": 58500,                   // 1500 × 2340 ÷ 60
  "overtimePay": 4687,                // 1500 × 1.25 × 150 ÷ 60（切り捨て）
  "nightPay": 187,                    // 1500 × 0.25 × 30 ÷ 60（切り捨て）
  "grossPay": 63375,                  // 58500 + 4687.5 + 187.5（合計後に切り捨て）
  "deductions": [
    {
      "itemName": "健康保険",
      "rate": 4.5,
      "amount": 2851
    },
    {
      "itemName": "厚生年金",
      "rate": 9.0,
      "amount": 5703
    },
    {
      "itemName": "雇用保険",
      "rate": 0.6,
      "amount": 380
    },
    {
      "itemName": "所得税",
      "rate": 2.5,
      "amount": 1584
    }
  ],
  "totalDeduction": 10518,            // 2851+5703+380+1584
  "netPay": 52857                     // 63375 - 10518
}
```

**ポイント**:
- 📊 **「給与明細書」として必要な全情報を提供**
- 基本給、残業手当、深夜手当を別々に記載
- 控除項目ごとに「項目名・率・金額」を記載
- **すべての金額は整数**（BigDecimal.setScale(0, RoundingMode.DOWN)）

---

## 🔄 DTO 仕様

### **PayrollResult（拡張）**
```java
public record PayrollResult(
    Long employeeId,
    String employeeName,                // ← 追加
    String targetMonth,
    BigDecimal grossPay,
    BigDecimal totalDeduction,
    BigDecimal netPay,
    LocalDateTime calculatedAt
)
```

### **AttendanceRequest（新規）**
```java
public record AttendanceRequest(
    Long employeeId,
    LocalDate workDate,
    Integer workMinutes,
    Integer overtimeMinutes,
    Integer nightMinutes
)
```

### **EmployeeDTO（新規）**
```java
public record EmployeeDTO(
    Long id,
    String name,
    BigDecimal baseHourlyWage
)
```

### **PayrollDetailResponse（新規）**
```java
public record PayrollDetailResponse(
    Long employeeId,
    String employeeName,
    String targetMonth,
    BigDecimal baseHourlyWage,
    int totalWorkMinutes,
    int totalOvertimeMinutes,
    int totalNightMinutes,
    BigDecimal basePay,
    BigDecimal overtimePay,
    BigDecimal nightPay,
    BigDecimal grossPay,
    List<DeductionDetail> deductions,
    BigDecimal totalDeduction,
    BigDecimal netPay
) {
    public record DeductionDetail(
        String itemName,
        BigDecimal rate,
        BigDecimal amount
    ) {}
}
```

---

## 🔒 月次確定（ロック）

| メソッド | パス | 説明 |
|---------|------|------|
| GET | `/api/payrolls/status?month=YYYY-MM` | `{month, status, confirmedAt}` を返す。未登録の月は `DRAFT` |
| POST | `/api/payrolls/confirm?month=YYYY-MM` | 月を `CONFIRMED` にする。計算結果がない月・確定済みの月は 409 |

確定済みの月に対する再計算（`POST /api/payrolls/calculate`）、勤怠の登録・編集（`POST /api/attendances`）、削除（`DELETE /api/attendances/{id}`）は 409 になります。確定を解除する API はありません。

勤怠登録では、各項目が 0〜1440 分であることに加え、通常勤務と残業の合計が 1440 分以内であることを検証します（深夜分は合計に含めません）。

---

## 👤 従業員マスタ

| メソッド | パス | 説明 |
|---------|------|------|
| GET | `/api/employees` | id 昇順の一覧（`id`, `name`, `baseHourlyWage`） |
| POST | `/api/employees` | 新規登録（201） |
| PUT | `/api/employees/{id}` | 氏名・時給を更新（該当 id がなければ 404） |

リクエストは `{"name": "鈴木 一郎", "hourlyWage": 1200}`。`name` は必須・100文字以内、`hourlyWage` は必須・1〜100000・小数第2位まで。氏名の重複は 409 です。削除 API はありません。

時給の変更は、未確定の月では給与を再計算すると反映されます。確定済みの月の明細は、計算時点の時給（`payrolls.base_hourly_wage`）を使います。

---

## 🕘 操作履歴（監査ログ）

`GET /api/audit-logs?limit=50`（`limit` は省略時 50、最大 500。1未満は 400）

`id`, `action`, `targetType`, `targetId`, `summary`, `createdAt` を新しい順に返します。`action` は `EMPLOYEE_CREATED` / `EMPLOYEE_UPDATED` / `ATTENDANCE_SAVED` / `ATTENDANCE_DELETED` / `PAYROLL_CALCULATED` / `PAYROLL_CONFIRMED` です。

ログは操作と同じトランザクションで保存します。失敗した操作は記録されず、ログを保存できない場合は操作も取り消されます。

---

## 🎯 エラーハンドリング

| ステータス | 説明 | 例 |
|-----------|------|-----|
| **200 OK** | 成功 | - |
| **400 Bad Request** | バリデーション失敗、不正な月形式、不正な JSON | `従業員IDは必須です。` |
| **404 Not Found** | 対象データがない（勤怠削除、給与明細） | `勤怠データが見つかりません: 99` |
| **409 Conflict** | 業務ルール違反（`IllegalStateException`） | `2026-12 は確定済みのため変更できません。` |
| **500 Internal Server Error** | サーバーエラー（詳細はサーバーログのみ） | `サーバーでエラーが発生しました。` |

**エラーレスポンス形式**（全 API 共通）:
```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "エラーメッセージ"
}
```

---

## 💰 金額処理のポイント

**すべての計算で RoundingMode.DOWN（1円未満切り捨て）を使用**

例:
```
基本給: 1500 × 2340 ÷ 60 = 58500.00 → 58500 ✅
残業手当: 1500 × 1.25 × 150 ÷ 60 = 4687.5 → 4687 ✅（切り捨て）
控除額: 控除項目ごとに切り捨ててから合計（一覧・明細共通）
  健康保険: 63375 × 4.5 ÷ 100 = 2851.875 → 2851 ✅（切り捨て）
```

---

## 📡 API 仕様一覧表

| 機能 | メソッド | エンドポイント | 説明 |
|------|---------|----------------|------|
| **1️⃣ 給与計算（名前付き）** | POST | `/api/payrolls/calculate?month=YYYY-MM` | 月次給与を計算・保存 |
| **2️⃣ 給与履歴参照** | GET | `/api/payrolls?month=YYYY-MM` | 保存済み給与を返す |
| **3️⃣ 従業員一覧** | GET | `/api/employees` | 従業員マスタを返す |
| **4️⃣ 勤怠登録** | POST | `/api/attendances` | 勤怠データ UPSERT |
| **5️⃣ 給与明細内訳** | GET | `/api/payrolls/{employeeId}/detail?month=YYYY-MM` | 計算根拠を返す |
| **6️⃣ 勤怠一覧** | GET | `/api/attendances?month=YYYY-MM&employeeId={任意}` | 日付昇順・従業員名付きで返す（月の形式が不正なら 400） |
| **7️⃣ 勤怠削除** | DELETE | `/api/attendances/{id}` | 成功は 204、存在しなければ 404。給与は再計算が必要 |

勤怠一覧のレスポンス項目: `id`, `employeeId`, `employeeName`, `workDate`, `workMinutes`, `overtimeMinutes`, `nightMinutes`

---

## ✅ 実装完了機能

✅ PayrollResult に employeeName 追加
✅ GET /api/payrolls?month=YYYY-MM で履歴参照
✅ GET /api/employees で従業員一覧取得
✅ POST /api/attendances で勤怠登録
✅ GET /api/payrolls/{employeeId}/detail?month=YYYY-MM で明細内訳
✅ すべての金額を BigDecimal + setScale(0, RoundingMode.DOWN) で整数化
✅ バリデーション機能（4項目）
✅ エラーハンドリング

