# 配置变更 Maker-Checker 通用模式设计

| 项目 | 说明 |
|------|------|
| 文档版本 | v1.0 |
| 日期 | 2026-06-30 |
| 状态 | 设计稿 |
| 关联文档 | [TECHNICAL_DESIGN.md](./TECHNICAL_DESIGN.md) |

---

## 1. 背景与目标

客户分类分级配置管理系统包含多个可写配置页面（规则、字段 Schema、得分映射、风险等级等）。监管与内控要求：**配置变更须双人复核（Maker-Checker）**，且不同配置域的 Maker / Checker 角色可能不同。

**现状：**

- 配置保存后立即生效（如 `RuleManagementService.saveRule` 直接写 CEP）
- 已有变更审计（`rule_revisions`）与 diff 能力（`RuleDiffService`），但无审批状态机
- JWT 已携带角色，RBAC 尚未落地
- `RuleSetDocument` 已有 `status` / `publishedAt` / `publishedBy`，可复用于发布型审批

**设计目标：**

1. **通用**：一套模型覆盖所有配置页面，新增页面只需注册域 + 实现 Handler
2. **可配置**：每个配置域独立设置 Maker / Checker 角色、是否允许自审、审批人数
3. **可扩展**：支持「提交即待审」与「草稿 → 发布」两种模式
4. **可审计**：审批全链路留痕，与现有 revision 审计衔接

---

## 2. 核心概念

```
┌─────────────────────────────────────────────────────────────────┐
│                     ApprovalPolicyRegistry                       │
│  配置域 → 审批策略（Maker 角色、Checker 角色、模式、约束）          │
└────────────────────────────┬────────────────────────────────────┘
                             │ 查询策略
                             ▼
┌──────────────┐    submit    ┌──────────────────┐   approve/reject
│  配置页面     │ ──────────▶ │  ChangeRequest    │ ◀────────────── 审批台
│  (Maker)     │              │  (通用变更单)      │
└──────────────┘              └────────┬─────────┘
                                       │ apply
                                       ▼
                            ┌──────────────────────┐
                            │ ConfigChangeHandler   │  按域调用现有 Service
                            │ (Strategy per domain) │
                            └──────────────────────┘
```

| 概念 | 说明 |
|------|------|
| **ConfigDomain（配置域）** | 逻辑分组，对应一类配置资源，如 `RULE`、`FIELD_SCHEMA` |
| **ApprovalPolicy（审批策略）** | 绑定到配置域，定义 Maker/Checker 角色及审批规则 |
| **ChangeRequest（变更单）** | 通用审批实体，存 before/after 快照与状态 |
| **ConfigChangeHandler（变更处理器）** | 域专属逻辑：校验、diff、落库 |
| **MakerCheckerService（编排服务）** | 统一入口：提交、审批、拒绝、撤回、应用 |

---

## 3. 配置域与页面对照

每个前端路由注册为一个 **ConfigDomain**，通过 `pageRoute` 关联 UI。

| ConfigDomain | 前端路由 | 资源标识 | 默认 Maker 角色 | 默认 Checker 角色 | 审批模式 |
|--------------|----------|----------|-----------------|-------------------|----------|
| `RULE` | `/rules/:type` | `ruleId` | `RULE_EDITOR` | `RULE_PUBLISHER` | SUBMIT_THEN_APPLY |
| `FIELD_SCHEMA` | `/admin/field-schemas` | `fieldKey` | `RULE_EDITOR` | `RULE_PUBLISHER` | SUBMIT_THEN_APPLY |
| `SCORE_MAPPING` | `/admin/score-mappings` | `mappingId` | `RULE_EDITOR` | `RULE_PUBLISHER` | SUBMIT_THEN_APPLY |
| `RISK_LEVEL` | `/risk-levels` | `levelCode` | `RULE_EDITOR` | `COMPLIANCE_OFFICER` | SUBMIT_THEN_APPLY |
| `CLASSIFICATION_CATEGORY` | `/admin/classification-categories` | `fieldCode` | `RULE_EDITOR` | `COMPLIANCE_OFFICER` | DRAFT_THEN_PUBLISH |
| `RULE_SET` | `/rules/:type`（批量发布） | `ruleSetId` | `RULE_EDITOR` | `RULE_PUBLISHER` | DRAFT_THEN_PUBLISH |

> **SUBMIT_THEN_APPLY**：单条变更提交 → 审批通过后立即写 ACTIVE 配置。  
> **DRAFT_THEN_PUBLISH**：变更写入 DRAFT 版本，审批通过后切换 ACTIVE 指针（适合规则集批量发布）。

策略可通过 MongoDB `approval_policies` 集合或 YAML 覆盖默认值，无需改代码。

---

## 4. 审批策略模型

```json
{
  "domain": "RISK_LEVEL",
  "enabled": true,
  "makerRoles": ["RULE_EDITOR"],
  "checkerRoles": ["COMPLIANCE_OFFICER", "RULE_PUBLISHER"],
  "requiredApprovals": 1,
  "allowSelfApproval": false,
  "mode": "SUBMIT_THEN_APPLY",
  "pageRoute": "/risk-levels",
  "displayName": "风险等级与转账额度",
  "constraints": {
    "highRiskLevelsRequireCompliance": ["R5", "R4", "R3"]
  }
}
```

| 字段 | 说明 |
|------|------|
| `makerRoles` | 可提交变更的角色列表（满足其一即可） |
| `checkerRoles` | 可审批的角色列表 |
| `requiredApprovals` | 需几位 Checker 通过（默认 1，高敏配置可设 2） |
| `allowSelfApproval` | 是否允许 Maker 兼任 Checker（默认 **false**，四眼原则） |
| `mode` | `SUBMIT_THEN_APPLY` \| `DRAFT_THEN_PUBLISH` \| `DISABLED`（直通写库） |
| `constraints` | 域扩展条件，如 R3+ 额度变更强制 `COMPLIANCE_OFFICER` 审批 |

**条件 Checker（可选增强）：** 当 `constraints.highRiskLevelsRequireCompliance` 命中时，审批人必须包含 `COMPLIANCE_OFFICER`，即使 `checkerRoles` 更宽。

---

## 5. 变更单模型

MongoDB 集合：`config_change_requests`

```json
{
  "id": "cr-20260630-001",
  "domain": "RULE",
  "operation": "UPDATE",
  "resourceId": "rule_age_segment",
  "resourceLabel": "年龄分段得分",
  "status": "PENDING",
  "mode": "SUBMIT_THEN_APPLY",
  "payloadBefore": { "...": "当前 ACTIVE 快照" },
  "payloadAfter": { "...": "Maker 提交的变更" },
  "diffSummary": "修改 2 个分段阈值",
  "changes": [
    { "field": "segments[1].max", "label": "分段上限", "oldValue": "40", "newValue": "45" }
  ],
  "maker": { "username": "zhangsan", "role": "RULE_EDITOR", "submittedAt": "..." },
  "approvals": [],
  "rejections": [],
  "appliedAt": null,
  "appliedRevisionId": null,
  "expiresAt": "2026-07-07T00:00:00Z"
}
```

### 5.1 状态机

```mermaid
stateDiagram-v2
    [*] --> DRAFT: Maker 保存草稿(可选)
    DRAFT --> PENDING: submit
    PENDING --> APPROVED: checker approve (达 requiredApprovals)
    PENDING --> REJECTED: checker reject
    PENDING --> WITHDRAWN: maker withdraw
    APPROVED --> APPLIED: handler apply
    APPROVED --> APPLY_FAILED: 落库失败
    PENDING --> EXPIRED: 超时未审
    REJECTED --> [*]
    WITHDRAWN --> [*]
    APPLIED --> [*]
    EXPIRED --> [*]
```

| 状态 | 含义 |
|------|------|
| `DRAFT` | Maker 本地草稿（仅 DRAFT_THEN_PUBLISH 模式） |
| `PENDING` | 已提交，等待 Checker |
| `APPROVED` | 审批通过，待 Handler 应用 |
| `APPLIED` | 已写入 ACTIVE 配置 |
| `REJECTED` | 被拒绝，不生效 |
| `WITHDRAWN` | Maker 撤回 |
| `EXPIRED` | 超时自动关闭 |

**并发控制：** 同一 `(domain, resourceId)` 在 `PENDING` 状态下不允许再次提交（409 Conflict），避免审批队列冲突。

---

## 6. 后端架构

### 6.1 包结构

```
com.bank.rating.makerchecker/
├── domain/
│   ├── ConfigDomain.java           # 配置域枚举
│   ├── ChangeOperation.java        # CREATE | UPDATE | DELETE
│   ├── ChangeRequestStatus.java
│   ├── ApprovalPolicy.java         # 审批策略
│   └── ChangeRequest.java          # 变更单领域对象
├── policy/
│   └── ApprovalPolicyRegistry.java # 策略注册与查询
├── handler/
│   ├── ConfigChangeHandler.java    # 策略接口
│   ├── RuleChangeHandler.java
│   ├── FieldSchemaChangeHandler.java
│   └── ...
├── service/
│   ├── MakerCheckerService.java    # 编排：submit / approve / reject / apply
│   └── ChangeRequestQueryService.java
├── security/
│   └── MakerCheckerAuthorization.java  # 角色与四眼校验
└── api/
    └── ChangeRequestController.java
```

### 6.2 ConfigChangeHandler 接口

每个配置域实现一个 Handler，复用现有 Service：

```java
public interface ConfigChangeHandler {
    ConfigDomain domain();

    /** 加载当前 ACTIVE 快照，用于 diff */
    Map<String, Object> loadCurrentSnapshot(String resourceId);

    /** 业务校验（复用 RuleValidationService 等） */
    void validate(ChangeOperation op, Map<String, Object> payloadAfter);

    /** 计算 diff（复用 RuleDiffService） */
    List<RuleChangeDto> diff(Map<String, Object> before, Map<String, Object> after);

    /** 审批通过后落库 */
    ApplyResult apply(ChangeRequest request);
}
```

**与现有代码衔接示例（RULE 域）：**

```
Maker 提交 payloadAfter
  → RuleChangeHandler.validate() 调用 RuleValidationService
  → RuleChangeHandler.diff() 调用 RuleDiffService
  → 创建 ChangeRequest (PENDING)
Checker approve
  → RuleChangeHandler.apply()
      → RuleManagementService.saveRule()  # 内部仍写 revision + updateRule
  → ChangeRequest → APPLIED
```

原先 `PUT /api/rules/{id}` 改为：

- **有审批策略且 enabled**：`POST /api/change-requests`（Maker）
- **DISABLED 模式**（如开发环境）：保持直通 `PUT`

### 6.3 MakerCheckerService 核心流程

**submit(domain, operation, resourceId, payloadAfter):**

1. 从 `ApprovalPolicyRegistry` 取策略；`mode=DISABLED` 则直通 Handler.apply
2. 校验当前用户 ∈ `makerRoles`
3. 检查无冲突 PENDING 变更单
4. Handler.validate + loadCurrentSnapshot + diff
5. 持久化 ChangeRequest，status = PENDING（或 DRAFT）

**approve(changeRequestId, comment):**

1. 校验当前用户 ∈ `checkerRoles`
2. 校验 `!allowSelfApproval` 时 approver ≠ maker
3. 校验域扩展 constraints（如合规官必审）
4. 记录 approval；达 `requiredApprovals` → status = APPROVED
5. 调用 Handler.apply → APPLIED；失败 → APPLY_FAILED 可重试

**reject(changeRequestId, reason):**

1. 同上 Checker 权限校验
2. status = REJECTED，记录 reason

### 6.4 API 设计

| 方法 | 路径 | 角色 | 说明 |
|------|------|------|------|
| GET | `/api/approval-policies` | 任意登录用户 | 返回当前用户可见的策略（含是否可 Maker/Checker） |
| GET | `/api/approval-policies/{domain}` | ADMIN | 管理策略 |
| PUT | `/api/approval-policies/{domain}` | ADMIN | 更新域策略 |
| POST | `/api/change-requests` | Maker | 提交变更 |
| GET | `/api/change-requests` | Checker+ | 待审列表（可按 domain 过滤） |
| GET | `/api/change-requests/mine` | Maker | 我提交的变更 |
| GET | `/api/change-requests/{id}` | 相关方 | 详情含 diff |
| POST | `/api/change-requests/{id}/approve` | Checker | 通过 |
| POST | `/api/change-requests/{id}/reject` | Checker | 拒绝 |
| POST | `/api/change-requests/{id}/withdraw` | Maker | 撤回 |
| GET | `/api/change-requests/pending-count` | Checker | 导航栏待审数量 |

**请求体示例（提交规则变更）：**

```json
{
  "domain": "RULE",
  "operation": "UPDATE",
  "resourceId": "rule_age_segment",
  "payloadAfter": { "...": "完整 Rule JSON" },
  "comment": "调整青年段年龄上限"
}
```

### 6.5 权限注解

在 Controller 层使用 Spring Security：

```java
@PreAuthorize("@makerCheckerAuth.canSubmit(authentication, 'RULE')")
@PostMapping("/change-requests")
public ChangeRequestDto submit(@RequestBody SubmitChangeRequest request) { ... }

@PreAuthorize("@makerCheckerAuth.canApprove(authentication, #id)")
@PostMapping("/change-requests/{id}/approve")
public ChangeRequestDto approve(@PathVariable String id, @RequestBody ApproveRequest body) { ... }
```

`MakerCheckerAuthorization` 读取 JWT role + ApprovalPolicy，集中实现四眼原则与 constraints。

---

## 7. 前端集成模式

### 7.1 通用 Hook：`useMakerChecker(domain)`

```typescript
const { policy, canSubmit, canApprove, submitChange, pendingForResource } =
  useMakerChecker('RULE');
```

页面加载时调用 `GET /api/approval-policies`，根据返回决定 UI：

| policy.mode | Maker 按钮 | Checker 入口 |
|-------------|-----------|--------------|
| `DISABLED` | 「保存」（直通 API） | 无 |
| `SUBMIT_THEN_APPLY` | 「提交审批」 | 审批台 |
| `DRAFT_THEN_PUBLISH` | 「保存草稿」「提交发布审批」 | 审批台 |

### 7.2 页面改造清单（以 RulesPage 为例）

1. 保存按钮：`canSubmit ? submitChange(...) : 禁用 + 提示无权限`
2. 若 `pendingForResource(ruleId)` 存在：编辑器只读，展示「待审批变更 #xxx」
3. 审批通过后刷新列表；复用 `RuleHistoryPanel` 展示 diff
4. 新增 `/admin/approvals` 审批队列页：按 domain  Tab 过滤，一键 approve/reject

### 7.3 审批台 UI

```
/admin/approvals
├── Tab: 全部 | 规则 | 字段 | 风险等级 | ...
├── 列表: 资源名 | 域 | Maker | 提交时间 | 摘要 | 操作
└── 详情抽屉: diff 视图（复用 RuleHistoryPanel 组件）
```

### 7.4 导航栏待审徽标

`GET /api/change-requests/pending-count` → Layout 显示红色数字，仅 Checker 角色可见。

---

## 8. 不同页面的策略差异示例

### 8.1 规则编辑（RULE）

- Maker: 业务规则配置员 `RULE_EDITOR`
- Checker: 规则发布员 `RULE_PUBLISHER`
- 监管锁定规则（`regulatoryLocked`）: Handler 层直接拒绝 submit
- 复用现有 `RuleDiffService` + `RuleHistoryPanel`

### 8.2 风险等级（RISK_LEVEL）

- Maker: `RULE_EDITOR`（业务申请 R2/R1 调整）
- Checker: `COMPLIANCE_OFFICER`（R5/R4/R3 强制合规审批，见 MOCK_DATA.md）
- constraints: `highRiskLevelsRequireCompliance: ["R5","R4","R3"]`

### 8.3 字段 Schema（FIELD_SCHEMA）

- Maker / Checker 同为 RULE 角色体系
- 删除操作需 `requiredApprovals: 2`（双 Checker）

### 8.4 规则集批量发布（RULE_SET）

- mode: `DRAFT_THEN_PUBLISH`
- Maker 在 DRAFT 规则集内任意修改，最后「提交发布审批」
- Checker 审批后调用 `POST /api/rulesets/{id}/publish`（设计文档 §6.2 已有定义）

---

## 9. 审计与合规

| 事件 | 存储位置 | 内容 |
|------|----------|------|
| 变更提交 | `config_change_requests` | before/after、diff、maker |
| 审批动作 | `config_change_requests.approvals[]` | checker、时间、comment |
| 配置落库 | 域原有审计（如 `rule_revisions`） | `appliedRevisionId` 反向关联 |
| 拒绝/撤回 | `config_change_requests` | reason、操作人 |

查询链路：**ChangeRequest → appliedRevisionId → RuleRevision**，满足监管追溯。

---

## 10. 实施路线

| 阶段 | 交付 | 依赖 |
|------|------|------|
| **MC-1** | 领域模型、ApprovalPolicyRegistry、MakerCheckerAuthorization | RBAC 落地（P4） |
| **MC-2** | CEP `config_change_requests` CRUD + ChangeRequestController | MC-1 |
| **MC-3** | RuleChangeHandler + RulesPage 接入 | MC-2 |
| **MC-4** | 审批台 UI + pending-count 徽标 | MC-3 |
| **MC-5** | FieldSchema / RiskLevel Handler | MC-3 |
| **MC-6** | RULE_SET DRAFT_THEN_PUBLISH + publish API | MC-2, 规则集版本 |

---

## 11. 设计原则总结

1. **配置域注册表** — 新页面 = 新 `ConfigDomain` + 新 `ConfigChangeHandler`，不改编排核心
2. **策略外置** — Maker/Checker 角色按域配置，支持运行时调整
3. **Handler 复用** — 审批通过后仍走现有 Service，audit 逻辑不重复
4. **四眼默认开启** — `allowSelfApproval=false`，Checker 角色独立配置
5. **渐进接入** — `mode=DISABLED` 可逐页开关，不影响未接入页面

---

## 12. 代码骨架

本仓库已添加以下骨架类（`backend/rating-service/.../makerchecker/`），供后续 MC-1 ~ MC-3 迭代实现：

- `ConfigDomain` / `ChangeRequestStatus` / `ApprovalPolicy` / `ChangeRequest`
- `ApprovalPolicyRegistry` — 内置默认策略，可扩展为 DB 加载
- `ConfigChangeHandler` — Handler 策略接口
- `MakerCheckerAuthorization` — 权限判定
- `MakerCheckerService` — 编排服务接口

前端类型定义见 `frontend/src/types/makerChecker.ts`。
