# 等级主数据 JSON 字段映射

业务将提供完整等级列表 JSON。本文件定义**期望结构**与现有 Mongo / API 字段的映射，便于替换种子数据。

> UI：本表对应元数据中心 **H5（等级→转账额度）**，见 [`BUSINESS_REQUIREMENTS.md`](BUSINESS_REQUIREMENTS.md) BR-008；**H4（分→等级）** 为独立的得分映射表，且按 **BR-009** 分零售 / 私行两套（同分段可对应不同 `gradeCode`）。

## 期望 JSON 形状（`grade-levels.json`）

```json
[
  {
    "gradeCode": "R2_MEDIUM",
    "displayNameChinese": "中风险 (R2)",
    "displayNameEnglish": "Medium Risk",
    "description": "普通客户默认区间",
    "dailyNonCounterLimit": 100000,
    "singleTransactionLimit": 50000,
    "dailyTransferLimit": 100000,
    "sortOrder": 2,
    "regulatoryLocked": false
  }
]
```

## 字段映射

| 业务 / JSON 字段 | Mongo `risk_level_configs` | API `RiskLevelConfig` | 说明 |
|------------------|----------------------------|------------------------|------|
| `gradeCode` | `riskLevel` (_id) | `riskLevel` | 等级编码 |
| `displayNameChinese` | `displayName` | `displayName` | 界面展示优先中文 |
| `displayNameEnglish` | `displayNameEnglish` | `displayNameEnglish` | 可选 |
| `description` | `description` | `description` | 适用说明 |
| `dailyNonCounterLimit` | `dailyNonCounterLimit` | `dailyNonCounterLimit` | 日累计非柜面上限 |
| `singleTransactionLimit` | `singleTransactionLimit` | `singleTransactionLimit` | 单笔非柜面上限 |
| `dailyTransferLimit` | `dailyTransferLimit` | `dailyTransferLimit` | 每日转账限额（可与非柜面日限相同或独立） |
| `sortOrder` | `sortOrder` | `sortOrder` | 展示排序 |
| `regulatoryLocked` | `regulatoryLocked` | `regulatoryLocked` | 监管锁定不可随意改 |

## 与得分映射的对齐

[`score_mappings`](../backend/rating-service/src/main/java/com/bank/rating/persistence/model/ScoreMappingDocument.java) 中每条 `riskLevel` **必须**等于某条 `gradeCode`。

评级结果中的 `transferLimit`：优先取命中等级的 `dailyNonCounterLimit`（与现引擎一致）；若业务要求改用 `dailyTransferLimit`，在收到正式 JSON 后统一切换。

## 替换流程

1. 用业务完整 JSON 覆盖 `backend/rating-service/src/main/resources/grade-levels.json`
2. 重置 Mongo：`docker compose -f docker-compose.demo.yml down -v && ... up -d mongodb`，重启 rating-service
3. 核对 `score_mappings` 中等级编码是否全部存在于新表
4. 前端「风险等级」页自动展示新字段

## 当前状态

仓库内 `grade-levels.json` 为**过渡种子**（由原 DataInitializer 硬编码导出），待业务正式 JSON 替换。
