# 客户分类分级规则引擎 — 技术设计文档

| 项目 | 说明 |
|------|------|
| 文档版本 | v1.0 |
| 日期 | 2026-06-06 |
| 状态 | 草案 |
| 关联需求 | [requirements.md](../requirements.md) |

---

## 1. 概述

### 1.1 背景

银行需要对客户进行风险评级，并依据评级结果限制转账额度。业务人员需通过 Web 界面配置规则（年龄段得分、收入分段、条件组合、监管黑名单等），系统在接收客户信息后自动求值，输出风险等级、转账额度及每条规则的得分明细。

### 1.2 目标

- **可配置**：分段阈值、枚举映射、组合条件、等级映射均可配置，无需改代码。
- **动态计算**：运行时加载规则，对客户事实（Facts）逐条求值并累加/短路。
- **分层继承**：~~基础规则（BASE）之上，零售（RETAIL）与私行（PRIVATE）可覆盖、禁用或追加规则。~~ **已废弃（BR-009）**：现行模型为**单一 BASE 规则集**；零售/私行差异仅体现在 `score_mappings`（同分可不同级），见 [IMPLEMENTATION_PLAN.md](./IMPLEMENTATION_PLAN.md)。
- **可审计**：评级结果及每条规则命中明细持久化，支持合规追溯。
- **安全发布**：前端多层校验 + 后端复核，避免无效规则进入生产。

### 1.3 技术栈

| 层级 | 技术 |
|------|------|
| 前端 | React、TypeScript、Zod（校验） |
| 后端 | Java 17+、Spring Boot 3.x |
| 规则引擎 | 自研轻量 JSON AST 引擎（见 §5） |
| 数据持久化 | MongoDB（**仅 CEP 服务访问**） |
| 本地 Demo | Docker Desktop（MongoDB 容器） |

### 1.4 架构约束

1. **本服务（Spring Boot）不得直连 MongoDB**；所有规则读写、评级结果落库均通过 **CEP 服务** HTTP API。
2. 前端仅调用本服务 API，不感知 MongoDB 与 CEP。
3. 本地开发/Demo 使用 Docker Desktop 启动 MongoDB，由 CEP 连接该实例。

---

## 2. 系统架构

### 2.1 总体架构

```
┌─────────────┐                    ┌──────────────────────────────────────┐
│  React 前端  │ ─── HTTPS ───────▶│     客户评级后台 (Spring Boot)         │
│  登录/规则编辑 │                    │  Auth │ RuleMgmt │ Rating │ RuleEngine │
│  校验/试算    │                    └───────────────────┬──────────────────┘
└─────────────┘                                        │ 仅 HTTP
                                                       ▼
                                        ┌──────────────────────────────┐
                                        │         CEP 服务              │
                                        │  规则 CRUD / 发布 / 评级落库   │
                                        └──────────────┬───────────────┘
                                                       │ 唯一 DB 访问方
                                                       ▼
                                        ┌──────────────────────────────┐
                                        │         MongoDB               │
                                        └──────────────────────────────┘
```

### 2.2 职责划分

| 组件 | 职责 |
|------|------|
| **React 前端** | 登录、规则可视化编辑、前端校验、试算预览、调用本服务 API |
| **Spring Boot 本服务** | 鉴权、规则编排、继承合并、规则引擎求值、对外 REST、调用 CEP |
| **CEP 服务** | 规则与评级数据的 CRUD、版本管理、MongoDB 读写（已有/独立服务） |
| **MongoDB** | 存储规则、配置、评级审计（仅 CEP 访问） |

### 2.3 数据流

| 数据类型 | 路径 |
|----------|------|
| 规则 / 字段 Schema / 得分映射 | 前端 → 本服务 → CEP → MongoDB |
| 客户评级请求 | 调用方 → 本服务 → CEP 读规则 → 本服务引擎求值 → CEP 写结果 |
| 评级历史查询 | 前端 → 本服务（代理）→ CEP |

### 2.4 后端分层

```
rating-api/              REST Controller、DTO、全局异常
rating-application/      RatingService、RuleManagementService、RuleValidationService
rating-domain/           领域模型、RuleRepository 端口、RatingRecordRepository 端口
rating-engine-core/      RuleEngine、ConditionEvaluator、SegmentEvaluator（无外部依赖）
rating-infrastructure/   CepClient、缓存、Security
```

**依赖原则**：`rating-engine-core`、`rating-domain` 不依赖 Spring、MongoDB、CEP。

---

## 3. 领域模型

### 3.1 客户类型与规则继承

> **状态（2026-07）**：本节描述的分层继承模型**已废弃**。现行实现：`RuleResolver` 只加载 BASE 业务规则；`customerType` 仅用于选择 score→grade 映射。历史继承字段（`inheritanceMode` / `baseRuleId`）保留兼容，新配置勿再使用 RETAIL/PRIVATE 分轨规则。

```
                    ┌─────────────────┐
                    │   BASE (基础)    │
                    │  全行通用规则     │
                    └────────┬────────┘
                             │ inherit + override
              ┌──────────────┴──────────────┐
              ▼                             ▼
    ┌─────────────────┐         ┌─────────────────┐
    │ RETAIL (零售)    │         │ PRIVATE (私行)   │
    └─────────────────┘         └─────────────────┘
```

| 继承模式 | 语义 |
|----------|------|
| `INHERIT` | 沿用 BASE 规则，不做修改 |
| `OVERRIDE` | 同 `baseRuleId` 规则被子集版本替换 |
| `DISABLE` | 禁用 BASE 中某条规则 |
| `APPEND` | 在 BASE 之上新增仅适用于该类型的规则 |

**合并顺序**：加载 BASE ACTIVE → 应用 DISABLE → 应用 OVERRIDE → 追加 APPEND → 按 `priority` 升序排序。

合并逻辑在 **本服务 `RuleResolver`** 中完成；CEP 分别存储各类型规则集，不提供合并（可选提供 `effective-config` 聚合接口以优化性能）。

### 3.2 客户事实（CustomerFacts）

评级输入，字段可扩展，键名与 `field_schemas` 一致：

```json
{
  "customerId": "C10086",
  "customerType": "RETAIL",
  "facts": {
    "gender": "MALE",
    "age": 32,
    "address": "上海市浦东新区XX路",
    "regionCode": "SH",
    "annualIncome": 500000,
    "companySize": "LARGE",
    "jobTitle": "GENERAL_MANAGER",
    "isRegulatoryBlacklist": false,
    "blacklistRegions": []
  }
}
```

### 3.3 规则类型

| 类型 | 说明 | 执行语义 |
|------|------|----------|
| `THRESHOLD_RULE` | 数值分段（年龄、收入） | 命中分段，累加 `score` |
| `SCORE_RULE` | 条件组合得分 | 条件为真则累加 `score` |
| `BLACKLIST_RULE` | 监管黑名单 | 强制最低等级/额度，可短路 |
| `OVERRIDE_RULE` | 强制覆盖 | 强制指定等级/额度 |

### 3.4 评级结果

```json
{
  "customerId": "C10086",
  "customerType": "RETAIL",
  "totalScore": 65,
  "riskLevel": "LOW",
  "transferLimit": 1000000,
  "forcedByBlacklist": false,
  "ruleSetVersion": "12",
  "evaluatedAt": "2026-06-06T10:00:00Z",
  "ruleHits": [
    {
      "ruleId": "rule_age_segment",
      "ruleName": "年龄分段得分",
      "ruleType": "THRESHOLD_RULE",
      "matched": true,
      "score": 20,
      "description": "年龄 32 → 分段 [25,40)"
    }
  ]
}
```

---

## 4. 规则引擎设计

### 4.1 技术选型

| 方案 | 结论 |
|------|------|
| **自研 JSON AST 引擎** | **采用**。与 MongoDB/CEP/前端模型 1:1 对齐，ruleHits 可控 |
| Drools | 不采用。需 JSON→DRL 编译层，与可视化 UI 双轨维护，成本高 |
| Easy Rules | 不采用。组合条件与分段表达力不足 |
| SpEL/MVEL 字符串 | 不采用为主方案。安全风险，仅可作为单条件求值内部实现 |

条件求值可选复用 **JsonLogic** 库；分段、黑名单、强制等级由自研 `ActionExecutor` 处理。

### 4.2 规则 JSON 结构

**分段规则示例：**

```json
{
  "id": "rule_age_segment_retail_v3",
  "name": "年龄分段得分",
  "ruleType": "THRESHOLD_RULE",
  "priority": 100,
  "enabled": true,
  "field": "age",
  "segments": [
    { "min": 0, "max": 18, "minInclusive": true, "maxInclusive": false, "score": 5 },
    { "min": 18, "max": 25, "minInclusive": true, "maxInclusive": false, "score": 10 },
    { "min": 25, "max": 40, "minInclusive": true, "maxInclusive": false, "score": 20 },
    { "min": 40, "max": null, "minInclusive": true, "maxInclusive": false, "score": 15 }
  ]
}
```

**组合条件规则示例：**

```json
{
  "id": "rule_age_job_combo",
  "ruleType": "SCORE_RULE",
  "priority": 200,
  "condition": {
    "type": "AND",
    "children": [
      { "type": "COMPARE", "field": "age", "operator": "GT", "value": 25 },
      { "type": "COMPARE", "field": "jobTitle", "operator": "EQ", "value": "GENERAL_MANAGER" }
    ]
  },
  "action": { "type": "ADD_SCORE", "score": 30 }
}
```

**黑名单规则示例：**

```json
{
  "id": "rule_regulatory_blacklist_sh",
  "ruleType": "BLACKLIST_RULE",
  "priority": 0,
  "condition": {
    "type": "OR",
    "children": [
      { "type": "COMPARE", "field": "isRegulatoryBlacklist", "operator": "EQ", "value": true },
      { "type": "COMPARE", "field": "blacklistRegions", "operator": "CONTAINS", "value": "SH_REGulatory" }
    ]
  },
  "action": {
    "type": "FORCE_RISK_LEVEL",
    "riskLevel": "LOWEST",
    "transferLimit": 1000,
    "stopFurtherEvaluation": true
  }
}
```

### 4.3 条件表达式 AST

```
ConditionNode
├── LOGICAL: AND | OR | NOT
├── COMPARE: field + operator + value
└── NESTED: 子条件

Operator（按 field_schema.dataType）
├── NUMBER:  EQ, NE, GT, GTE, LT, LTE, BETWEEN
├── ENUM:    EQ, NE, IN, NOT_IN
├── STRING:  EQ, CONTAINS
└── BOOLEAN: EQ
```

规则以 JSON AST 存储，**不存储** SpEL/DRL 字符串，避免注入与维护困难。

### 4.4 执行算法

```
1. 按 priority 升序遍历 enabled 规则
2. 对每条规则：
   a. THRESHOLD_RULE → SegmentEvaluator 匹配 field 值
   b. 其他 → ConditionEvaluator 匹配 condition 树
   c. 未命中 → 记录 ruleHit(matched=false)（可配置）
   d. 命中 → 执行 action，记录 ruleHit
3. BLACKLIST/OVERRIDE 且 stopFurtherEvaluation → 立即返回
4. 无强制等级时 → ScoreMapping 将 totalScore 映射为 riskLevel + transferLimit
5. 返回 RatingResult（含 ruleHits）
```

### 4.5 得分映射

```json
{
  "customerType": "RETAIL",
  "mappings": [
    { "minScore": 0,  "maxScore": 30,  "riskLevel": "HIGH",   "transferLimit": 50000 },
    { "minScore": 31, "maxScore": 60,  "riskLevel": "MEDIUM", "transferLimit": 200000 },
    { "minScore": 61, "maxScore": 100, "riskLevel": "LOW",    "transferLimit": 1000000 }
  ]
}
```

### 4.6 核心接口

```java
public interface RuleEngine {
    RatingResult evaluate(CustomerFacts facts, EffectiveRuleSet ruleSet);
}

public interface RuleResolver {
    EffectiveRuleSet resolve(CustomerType type);
}

public interface ConditionEvaluator {
    boolean matches(ConditionNode node, CustomerFacts facts);
}
```

---

## 5. CEP 服务集成

### 5.1 集成原则

- 本服务通过 **CepClient**（Feign / WebClient）调用 CEP。
- 规则读取与存储、评级结果落库 **全部经 CEP**。
- 本服务对 ACTIVE 规则集做 **内存/Redis 缓存**，发布成功后失效。

### 5.2 CEP API 契约

#### 规则与配置

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/v1/field-schemas` | 字段元数据 |
| GET | `/v1/rulesets?customerType={type}&status=ACTIVE` | 生效规则集 |
| GET | `/v1/rulesets/{id}/rules` | 规则集下全部规则 |
| GET | `/v1/rules/{ruleId}` | 单条规则 |
| POST | `/v1/rulesets` | 创建草稿规则集 |
| PUT | `/v1/rulesets/{id}` | 更新草稿 |
| POST | `/v1/rules` | 新增规则 |
| PUT | `/v1/rules/{ruleId}` | 更新规则 |
| DELETE | `/v1/rules/{ruleId}` | 删除/软删 |
| POST | `/v1/rulesets/{id}/publish` | 发布 |
| POST | `/v1/rulesets/{id}/rollback` | 回滚 |
| GET | `/v1/score-mappings?customerType={type}&status=ACTIVE` | 得分映射 |

#### 评级结果

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/v1/rating-records` | 保存评级结果 + ruleHits |
| GET | `/v1/rating-records?customerId={id}` | 评级历史 |
| GET | `/v1/rating-records/{recordId}` | 详情 |

**幂等**：`POST /v1/rating-records` 请求头 `Idempotency-Key: {requestId}`。

#### 可选聚合接口

```
GET /v1/effective-config?customerType=RETAIL
→ { ruleSet, rules[], scoreMapping, fieldSchemas[] }
```

### 5.3 本服务 CEP 客户端

```
rating-infrastructure/cep/
├── CepClient.java
├── CepRuleRepositoryAdapter.java    # 实现 RuleRepository
├── CepRatingRepositoryAdapter.java  # 实现 RatingRecordRepository
├── CepClientConfig.java             # 超时、重试、鉴权
└── RuleSetCache.java                # ACTIVE 规则集缓存
```

### 5.4 缓存策略

| 缓存 Key | TTL | 失效触发 |
|----------|-----|----------|
| `cep:ruleset:ACTIVE:{type}` | 5min | publish 成功、version 变更 |
| `cep:score-mapping:ACTIVE:{type}` | 5min | 映射更新 |
| `cep:field-schemas` | 1h | 字段变更 |

Draft 规则与 preview **不缓存**，实时调 CEP。

### 5.5 配置示例

```yaml
cep:
  base-url: http://localhost:8081
  connect-timeout: 3s
  read-timeout: 15s
  auth:
    type: bearer
    token: ${CEP_SERVICE_TOKEN}

rating:
  cache:
    enabled: true
    ruleset-ttl: 5m
  rule-hits:
    include-unmatched: false
```

---

## 6. 本服务 API 设计

### 6.1 认证

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/auth/login` | 登录，返回 JWT |
| POST | `/api/auth/logout` | 登出 |
| GET | `/api/auth/me` | 当前用户与权限 |

**角色**：`RULE_VIEWER` | `RULE_EDITOR` | `RULE_PUBLISHER` | `RATING_OPERATOR`

### 6.2 规则管理

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/field-schemas` | 代理 CEP，供前端动态表单 |
| GET | `/api/rulesets?type={type}&status={status}` | 规则集列表 |
| GET | `/api/rulesets/{type}/effective` | 合并 BASE+类型 后的生效规则预览 |
| POST | `/api/v1/rules/validate` | 校验规则（不落库） |
| POST | `/api/rules` | 新增规则 → CEP |
| PUT | `/api/rules/{id}` | 更新规则 → CEP |
| POST | `/api/rulesets/{id}/publish` | 发布 → CEP |
| POST | `/api/rulesets/{id}/rollback` | 回滚 → CEP |

### 6.3 评级

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/v1/rating/evaluate` | 正式评级：读规则 → 引擎 → 写 CEP |
| POST | `/api/v1/rating/preview` | 试算：读规则 → 引擎，**不写 CEP** |
| GET | `/api/rating/history?customerId={id}` | 代理 CEP 查询历史 |

### 6.4 正式评级接口

**请求：**

```http
POST /api/v1/rating/evaluate
Content-Type: application/json
Authorization: Bearer {token}
```

```json
{
  "requestId": "req-20260606-001",
  "customerId": "C10086",
  "customerType": "RETAIL",
  "facts": {
    "gender": "MALE",
    "age": 32,
    "annualIncome": 500000,
    "jobTitle": "GENERAL_MANAGER",
    "isRegulatoryBlacklist": false
  }
}
```

**响应（200 = 评级成功且 CEP 落库成功）：**

```json
{
  "requestId": "req-20260606-001",
  "customerId": "C10086",
  "totalScore": 65,
  "riskLevel": "LOW",
  "transferLimit": 1000000,
  "forcedByBlacklist": false,
  "cepRecordId": "cep-rating-abc123",
  "ruleHits": [ "..." ]
}
```

### 6.5 评级流程

```
1. 校验 request / facts
2. RuleResolver.resolve(customerType) → 从 CEP 加载（或缓存）并合并规则
3. RuleEngine.evaluate(facts, effectiveRuleSet)
4. CepClient.save(ratingRecord) 含 summary + ruleHits + factsSnapshot
5. 返回 RatingResponse
```

---

## 7. 前端设计

### 7.1 页面结构

```
/login
/rules
  ├── /rules/base           基础规则
  ├── /rules/retail         零售覆盖
  ├── /rules/private        私行覆盖
  └── /rules/preview        合并预览 + 试算
/rating/test                单客户试算
/audit                      评级历史（代理 CEP）
```

### 7.2 核心组件

| 组件 | 职责 |
|------|------|
| `CustomerTypeTabs` | BASE / RETAIL / PRIVATE 切换 |
| `RuleListPanel` | 规则列表，priority 拖拽 |
| `ThresholdRuleEditor` | 年龄/收入分段编辑 |
| `ConditionBuilder` | AND/OR 可视化条件树 |
| `EnumScoreMapper` | 枚举 → 得分 |
| `BlacklistRuleEditor` | 监管黑名单规则 |
| `ScoreMappingEditor` | 得分区间 → 等级 → 额度 |
| `PreviewPanel` | 样例客户试算 + ruleHits 展示 |
| `ValidationSummary` | 校验错误汇总 |

### 7.3 规则编辑 UX

- BASE 规则在 RETAIL/PRIVATE 视图中只读展示；覆盖项高亮，禁用项删除线。
- 草稿 autosave；发布前必须试算通过。
- 未保存变更切换 Tab 时提示确认。

---

## 8. 规则校验设计

### 8.1 四层校验

```
L1 Schema 校验（即时）     → 必填、类型、格式
L2 业务语义校验（保存前）   → 分段重叠、条件完整、继承引用
L3 试算预览（发布前必须）   → POST /rating/preview 验证可执行
L4 服务端校验（最后一道闸） → RuleValidationService，防 API 绕过
```

### 8.2 门禁策略

| 操作 | 条件 |
|------|------|
| 保存草稿 | L1 + L2 无 error（warning 允许） |
| 发布 | L1 + L2 无 error + 至少一次 preview 成功 + 试算后无未保存改动 |
| 正式评级 | 仅 ACTIVE 规则集（服务端保证） |

### 8.3 L2 业务规则摘要

| 类别 | 校验项 |
|------|--------|
| 分段 | 至少 1 段；min < max；段间不重叠 |
| 条件 | 非空；树深度 ≤ 5；字段/运算符与 field_schema 匹配 |
| 继承 | OVERRIDE/DISABLE 的 baseRuleId 存在于 BASE |
| 规则集 | 得分映射区间连续不重叠；不可全部 disabled |
| 黑名单 | 必须含 FORCE_RISK_LEVEL + transferLimit |

### 8.4 统一错误模型

```typescript
interface ValidationIssue {
  path: string;           // "segments[2].max"
  ruleId?: string;
  code: string;           // SEGMENT_OVERLAP | UNKNOWN_FIELD | ...
  message: string;
  severity: 'error' | 'warning';
}

interface RuleValidationResult {
  valid: boolean;         // 无 error 即为 true
  issues: ValidationIssue[];
}
```

前后端 **错误 code 对齐**；后端 `RuleValidationService` 与引擎共用 `ConditionEvaluator` / `SegmentValidator`，避免双标准。

### 8.5 前端技术

- **Zod**：Schema 定义（`ruleSchemas.ts`）
- **validateRuleSet.ts**：分段重叠、继承、得分映射校验
- **useRuleValidation**：debounce 300ms 本地校验
- **useRulePreview**：试算状态与 `ruleSetHash` 防篡改

---

## 9. MongoDB 数据模型（CEP 侧）

本服务不直连库；以下为 CEP 落库参考，便于联调与 Demo 种子数据。

| 集合 | 内容 |
|------|------|
| `field_schemas` | 字段元数据（类型、运算符、枚举值） |
| `rule_sets` | 规则集版本（BASE/RETAIL/PRIVATE，draft/active/archived） |
| `rules` | 规则明细 |
| `score_mappings` | 得分 → 风险等级 → 转账额度 |
| `rating_records` | 评级汇总 + facts 快照 |
| `rating_rule_hits` | 规则得分明细（或嵌套于 rating_records） |

**索引建议（CEP 实现）：**

- `rules`: `{ ruleSetId: 1, priority: 1 }`
- `rule_sets`: `{ customerType: 1, status: 1 }`
- `rating_records`: `{ customerId: 1, evaluatedAt: -1 }`，`{ requestId: 1 }` 唯一

---

## 10. 本地 Demo 环境

### 10.1 拓扑

```
Docker Desktop
├── mongodb:27017          ← CEP 连接
├── cep-service:8081       ← 连 mongodb
├── rating-service:8080    ← 连 cep-service
└── mongo-express:8082     ← 可选，查看数据
```

前端在宿主机 `npm start` → `http://localhost:8080`。

### 10.2 docker-compose 要点

- MongoDB 容器挂载 `scripts/mongo-init/` 初始化 field_schemas、BASE 规则、score_mappings。
- CEP 环境变量：`SPRING_DATA_MONGODB_URI=mongodb://demo:demo123@mongodb:27017/cep?authSource=admin`
- 本服务环境变量：`CEP_BASE_URL=http://cep-service:8081`
- **本服务、前端任何环境均不配置 MongoDB 连接串。**

### 10.3 启动顺序

1. `docker compose up -d mongodb`
2. 启动 CEP（容器或 IDE，指向 MongoDB）
3. 启动本服务（`application-local.yml`）
4. 启动 React 前端

---

## 11. 安全与非功能需求

### 11.1 安全

| 项 | 措施 |
|----|------|
| 前端 → 本服务 | JWT + RBAC |
| 本服务 → CEP | Bearer Token / mTLS |
| 规则 API | 写操作需 RULE_EDITOR / RULE_PUBLISHER |
| 输入 | facts 字段白名单校验（field_schemas） |

### 11.2 非功能需求

| 维度 | 指标 |
|------|------|
| 单客户评级延迟 | < 50ms（规则 < 200 条，缓存命中） |
| 可用性 | CEP 不可用时：有缓存可继续评级；无缓存返回 503 |
| 幂等 | requestId 贯穿 evaluate 与 CEP 落库 |
| 审计 | 规则变更日志；评级 ruleHits 全量落 CEP |
| 一致性 | 发布采用版本指针切换；200 表示「已评级且 CEP 已落库」 |

### 11.3 异常处理

| 场景 | 行为 |
|------|------|
| CEP 读规则失败 | 尝试缓存；失败 503 |
| 引擎求值异常 | 422，不写 CEP |
| 引擎成功、CEP 写失败 | 502/503；调用方可凭 requestId 重试 |
| 发布成功、缓存未清 | TTL + version 校验兜底 |

---

## 12. 模块与包结构（Java）

```
customer-rating/
├── rating-api/
│   └── controller/   AuthController, RuleController, RatingController
├── rating-application/
│   └── service/      RatingService, RuleManagementService, RuleValidationService
├── rating-domain/
│   └── model/        Rule, RuleSet, ConditionNode, CustomerFacts, RatingResult
├── rating-engine-core/
│   └── engine/       DefaultRuleEngine, ConditionEvaluator, SegmentEvaluator
├── rating-infrastructure/
│   └── cep/          CepClient, adapters, cache, security
└── rating-validation/  # 可选独立模块，供 engine 与 api 共用
    └── validator/    SegmentValidator, ConditionValidator, InheritanceValidator
```

---

## 13. 实施路线图

| 阶段 | 交付物 |
|------|--------|
| **P1** | 领域模型、自研引擎核心、CEP Client 骨架、evaluate/preview API |
| **P2** | 规则 CRUD 代理、RuleResolver 继承合并、RuleSet 缓存 |
| **P3** | React 规则编辑器、Zod 校验、试算面板 |
| **P4** | 登录/RBAC、validate API、发布门禁 |
| **P5** | Docker Demo、mongo-init 种子、联调文档 |
| **P6** | 性能优化、监控、批量评级（可选） |

---

## 14. 设计决策记录（ADR 摘要）

| ID | 决策 | 理由 |
|----|------|------|
| ADR-001 | MongoDB 仅 CEP 访问 | 数据层统一治理，本服务无 DB 依赖 |
| ADR-002 | 自研 JSON AST 规则引擎 | 与 UI/CEP 模型一致，ruleHits 一等公民 |
| ADR-003 | 规则继承在本服务 RuleResolver | CEP 存分片规则集，合并逻辑与业务耦合 |
| ADR-004 | 前端 L1–L3 + 后端 L4 校验 | 防止无效规则入库与运行时异常 |
| ADR-005 | 发布前必须 preview 成功 | 结构化校验无法覆盖全部运行时边界 |
| ADR-006 | 正式评级同步写 CEP | 200 语义清晰；后续可演进异步 |
| ADR-007 | 本地 Demo 用 Docker MongoDB | 仅 CEP 连接，与本服务解耦 |

---

## 15. 附录

### 15.1 术语表

| 术语 | 说明 |
|------|------|
| CEP | 配置与持久化服务，唯一 MongoDB 访问方 |
| Facts | 客户事实属性，规则求值输入 |
| ruleHits | 每条规则的命中与得分明细 |
| EffectiveRuleSet | BASE 与类型规则合并后的可执行规则集 |

### 15.2 后续文档

- OpenAPI 3.0 规范（本服务 + CEP 契约）
- 规则 JSON Schema 正式定义
- 前端 ValidationIssue 错误码完整列表
- Docker Compose 与 mongo-init 脚本

---

*文档结束*
