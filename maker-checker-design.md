# Maker-Checker（双人复核）详细设计与实施方案

| 项目 | 说明 |
|------|------|
| 文档版本 | v1.1 |
| 日期 | 2026-07-22 |
| 状态 | **规划定稿方向**（整套配置规则标准流程；实现待「开始实现」） |
| 适用范围 | `customer-classification-solution` / `rating-service` + `frontend` |
| 关联 | 规则管理、得分映射、字段 Schema、等级/强制定级等配置；评级引擎只读生效配置；[`docs/BUSINESS_REQUIREMENTS.md`](docs/BUSINESS_REQUIREMENTS.md) **BR-007** |

---

## 1. 目标与边界

### 1.1 标准定义

| 角色 | 职责 |
|------|------|
| **Maker（经办）** | 发起变更：新建/修改/停用规则、字段、得分映射、名单等；提交审批单 |
| **Checker（复核）** | 登录后查看**待审批队列**；审阅 diff、批准或驳回；**批准后**变更才进入生产生效态 |

核心约束：**同一人不能既对同一变更单做 Maker 又做 Checker**（职责分离 / Segregation of Duties, SoD）。校验必须以用户 ID 为准，不能仅比较展示名。

### 1.1.1 权限模型（本系统职责边界）

| 层 | 谁负责 | 本仓库做什么 |
|----|--------|--------------|
| AD 组 → Maker/Checker 映射 | **SSO / 身份服务** | **不做**：不设计 AD 同步、组查询、映射表维护流程 |
| JWT / 会话中的权限声明 | SSO 签发或网关注入 | 消费即可 |
| **Authority 定义与鉴权** | **本系统** | **只定义**标准 authority，并在 API / UI 按 authority 授权 |

**本系统标准 Authority（规划命名，实现时与 Spring `GrantedAuthority` 对齐）：**

| Authority | 含义 | 典型能力 |
|-----------|------|----------|
| `RATING_CONFIG_MAKER` | 经办 | 创建/编辑草稿、提交、撤回、查看本人变更单 |
| `RATING_CONFIG_CHECKER` | 复核 | 查看待办、批准/驳回（受 SoD） |
| `RATING_CONFIG_VIEWER` | 只读 | 生效配置与审批历史只读 |
| `RATING_CONFIG_ADMIN` | 管理 | 紧急冻结等；**默认不绕过复核** |

说明：

1. 业务口语中的 Maker / Checker = 持有上表对应 authority 的用户。  
2. 一人可同时持有 Maker + Checker（AD 组叠加），但 **SoD 仍禁止批准自己提交的单**。  
3. 演示环境可用本地账号模拟 authority；生产由 SSO 按 AD 组映射后写入 token，本系统**只认 authority，不关心映射过程**。

### 1.2 纳入范围（按优先级）

| 优先级 | 对象 | 说明 |
|--------|------|------|
| **P0** | 业务规则 `Rule` 变更 | 当前 `PUT /api/rules/{id}` 直接写库，是最大合规缺口；Phase 1 必须覆盖 |
| **P0** | 规则集发布（BASE/RETAIL/PRIVATE 生效切换） | 若后续存在草稿→发布，须走同一变更单模型 |
| **P1** | 得分映射 `ScoreMapping` | 直接影响风险等级与转账额度 |
| **P1** | 字段 Schema 增改 | 影响引擎可配置面 |
| **P2** | 风险等级额度表 | 非 `regulatoryLocked` 的项应走复核 |
| **排除** | 试算 `preview`、只读查询、登录 | 不改生产配置 |
| **特殊** | `REGULATORY` / `locked` 规则 | **禁止 Maker 修改**；不允许进入 `PENDING_REVIEW` |

### 1.3 与现有能力的关系

**现状：**

- `RuleManagementService.saveRule`：直接 `updateRule`，事后写 `rule_revisions`
- 已有：`RuleDiffService`、监管锁定、`rule_revisions` 历史与对比 UI
- 认证：JWT；当前演示账号单一 `admin`，无 Maker/Checker 角色分离

**目标形态：**

```
变更 → Draft / Pending → Checker 审批 → 生效 + 审计
              ↓ reject
         Rejected（可修改再提）
```

原则：审批通过才 apply；评级引擎只读生效态配置。

### 1.4 设计原则（实现时必须遵守）

1. **生产配置只读于生效态**；`RuleResolver` / `StrategyStore` 读规则时不得读取 DRAFT/PENDING。
2. **变更以 ChangeRequest（变更单）为中心**，禁止业务写接口直接改生效库（紧急通道除外且须审计标记）。
3. **批准后才 apply**，并生成不可篡改的审计记录。
4. **四眼校验在服务端强制执行**；前端隐藏按钮不算合规。
5. **复用**现有 `RuleDiffService` 生成 `changes[]`；批准时写入 `rule_revisions` 并关联 `changeRequestId`。

---

## 2. 总体架构

```
┌─────────────┐     submit      ┌──────────────────┐     approve      ┌─────────────────┐
│  Maker UI   │ ───────────────▶│  ChangeRequest   │ ───────────────▶│ Active Config   │
│  编辑草稿    │                 │  PENDING_REVIEW  │                  │ rules / mappings│
└─────────────┘                 └────────┬─────────┘                  └────────▲────────┘
                                         │ reject                               │
                                         ▼                                      │
                                 ┌───────────────┐                              │
                                 │   REJECTED    │── Maker 修改后重新 submit ────┘
                                 └───────────────┘
                                         │
                                         ▼
                                 ┌──────────────────┐
                                 │ Audit / History  │  （谁提、谁批、diff、时间）
                                 │ rule_revisions   │
                                 └──────────────────┘
```

**数据流：**

| 阶段 | 行为 |
|------|------|
| Maker 保存草稿 | 只写 `change_requests`（status=`DRAFT`），不改 `rules` |
| Maker 提交 | `DRAFT`/`REJECTED` → `PENDING_REVIEW`；记录 `submittedAt`、锁定 `baseVersion` |
| Checker 批准 | SoD + 版本校验 → apply `snapshotAfter` 到生效集合 → 写 revision → `APPROVED` |
| Checker 驳回 | `comment` 必填 → `REJECTED`；生效库不变 |

---

## 3. 状态机

### 3.1 ChangeRequest 状态

```
DRAFT ──submit──▶ PENDING_REVIEW ──approve──▶ APPROVED（终态，已 apply）
  ▲                     │
  │                     ├──reject──▶ REJECTED ──edit──▶ DRAFT
  │                     │
  └──cancel─────────────┘
                        └──（可选二期）expire / withdraw
```

| 状态 | 含义 | 允许操作 |
|------|------|----------|
| `DRAFT` | Maker 草稿，未提交 | Maker 编辑/删除/提交 |
| `PENDING_REVIEW` | 待复核 | Checker 批准/驳回；Maker 可撤回 → `DRAFT` |
| `APPROVED` | 已批准并落生效库 | 只读 |
| `REJECTED` | 已驳回 | Maker 改内容后回到 `DRAFT` 再提 |
| `CANCELLED` | 作废 | 只读 |

非法状态迁移必须返回 `400`/`409`。

### 3.2 并发与版本（乐观锁）

- 每条生效规则（及后续扩展的映射/字段）带整数 `configVersion`（初始 `1`）。
- 提交时写入 `baseVersion = 当前生效 configVersion`。
- **批准时**校验：`current.configVersion == cr.baseVersion`，否则 `409 Conflict`（提示「目标已被其他变更生效，请基于最新版本重新发起」）。
- **同一 `targetId` 同时只允许一条** `PENDING_REVIEW`（首期互斥；重复提交返回 `409`）。

---

## 4. 数据模型（MongoDB）

### 4.1 新集合 `change_requests`

文档字段约定：

```json
{
  "_id": "cr_8f3a2c01",
  "requestType": "RULE_UPDATE",
  "targetType": "RULE",
  "targetId": "rule_AO_DATE_OF_BIRTH",
  "customerType": "BASE",
  "status": "PENDING_REVIEW",
  "title": "调整出生日期分段得分",
  "reason": "业务要求提高 41-45 岁风险权重",
  "baseVersion": 3,
  "snapshotBefore": { },
  "snapshotAfter": { },
  "changes": [
    {
      "field": "enumScores[F].score",
      "label": "41-45 分段得分",
      "oldValue": "5",
      "newValue": "6"
    }
  ],
  "maker": {
    "userId": "u_zhang",
    "username": "zhangsan",
    "submittedAt": "2026-07-22T10:00:00Z"
  },
  "checker": {
    "userId": null,
    "username": null,
    "reviewedAt": null,
    "comment": null
  },
  "createdAt": "2026-07-22T09:50:00Z",
  "updatedAt": "2026-07-22T10:00:00Z"
}
```

**`requestType` 枚举（首期先实现带 RULE_ 前缀的）：**

- `RULE_CREATE` | `RULE_UPDATE` | `RULE_DISABLE`
- （P1）`SCORE_MAPPING_UPDATE` | `FIELD_SCHEMA_CREATE` | `FIELD_SCHEMA_UPDATE`

**`targetType`：** `RULE` | `SCORE_MAPPING` | `FIELD_SCHEMA` | `RISK_LEVEL_CONFIG`

### 4.2 生效规则扩展（`rules` 集合）

在现有 `RuleDocument` 上增加：

| 字段 | 类型 | 说明 |
|------|------|------|
| `configVersion` | int | 每次批准 apply +1；种子数据设为 `1` |
| `lastChangeRequestId` | String | 最近一次生效的变更单 ID |
| `effectiveFrom` | Instant | 最近生效时间 |
| `effectiveBy` | String | 批准人 username（Checker） |

### 4.3 与 `rule_revisions` 的关系（推荐方案 A）

**采用方案 A：**

- 审批 **通过时** 写一条 `rule_revisions`
- 增加字段 `changeRequestId`
- 保留现有规则历史 UI；diff 内容与变更单 `changes` 一致或可由快照再算

不采用方案 B（废弃 revision）：避免推倒现有前端历史能力。

### 4.4 用户与 Authority（非 SSO 实现）

本系统**不**实现「AD 组 → 角色」同步；只约定 JWT / SecurityContext 中须具备的 claims：

| Claim | 说明 |
|-------|------|
| `userId` | 稳定用户 ID（SoD 主键） |
| `username` | 展示/审计用 |
| `authorities[]` | 含 `RATING_CONFIG_MAKER` / `RATING_CONFIG_CHECKER` 等（见 §1.1.1） |

| Authority | 能力 |
|-----------|------|
| `RATING_CONFIG_MAKER` | 创建/编辑草稿、提交、撤回、查看自己的单与生效配置 |
| `RATING_CONFIG_CHECKER` | 查看**待审批队列**、批准/驳回（**不能批自己提交的单**）；只读生效配置 |
| `RATING_CONFIG_ADMIN` | 紧急冻结等；**默认不绕过复核** |
| `RATING_CONFIG_VIEWER` | 只读生效配置与审批历史 |

**演示账号（本地 Auth 模拟 SSO 已注入 authority；实现时可选）：**

| username | password | authorities |
|----------|----------|-------------|
| `maker` | `maker123` | `RATING_CONFIG_MAKER` |
| `checker` | `checker123` | `RATING_CONFIG_CHECKER` |
| `admin` | `admin123` | Maker + Checker + Admin（仍受 SoD） |

Spring 鉴权示例：`hasAuthority('RATING_CONFIG_CHECKER')`（若沿用 `ROLE_` 前缀，实现时统一一种约定并写进 SecurityConfig）。

---

## 5. API 设计

Base path：`/api`（与现有前端代理一致）。除特别说明外均需登录。

### 5.1 变更单 API

| 方法 | 路径 | Authority | 说明 |
|------|------|-----------|------|
| `POST` | `/api/change-requests` | MAKER | 创建草稿 |
| `PUT` | `/api/change-requests/{id}` | MAKER | 仅 `DRAFT`/`REJECTED` 可改 `snapshotAfter`/`title`/`reason` |
| `POST` | `/api/change-requests/{id}/submit` | MAKER | → `PENDING_REVIEW`；**触发通知 Checker** |
| `POST` | `/api/change-requests/{id}/withdraw` | MAKER | 待审撤回 → `DRAFT` |
| `POST` | `/api/change-requests/{id}/cancel` | MAKER | 草稿/驳回作废 → `CANCELLED` |
| `GET` | `/api/change-requests` | 登录用户 | 查询参数见下 |
| `GET` | `/api/change-requests/pending` | CHECKER | **Checker 待办快捷入口**（等价 `pendingForMe=true`） |
| `GET` | `/api/change-requests/{id}` | 登录用户 | 详情 + diff |
| `POST` | `/api/change-requests/{id}/approve` | CHECKER | SoD → apply → `APPROVED`；**通知 Maker 已批准** |
| `POST` | `/api/change-requests/{id}/reject` | CHECKER | body：`{ "comment": "..." }` 必填；**通知 Maker 已驳回** |

**`GET /api/change-requests` 查询参数：**

- `status`：可选，多值或单值
- `mine=true`：仅当前用户作为 Maker 的单
- `pendingForMe=true`：`PENDING_REVIEW` 且 `maker.userId != 当前用户`（**Checker 登录后待审批列表**）
- `targetId`：可选
- `requestType`：可选

**Checker 待办语义（标准）：** 持有 `RATING_CONFIG_CHECKER` 的用户登录后，默认落地或可进入「待审批」页；列表 = 全部 `PENDING_REVIEW` 且非本人提交的变更单（首期**不**按 AD 组再细分审批人池；凡 Checker 均可看见，批准仍受 SoD）。

### 5.2 请求/响应示例

**创建草稿 `POST /api/change-requests`：**

```json
{
  "requestType": "RULE_UPDATE",
  "targetId": "rule_AO_DATE_OF_BIRTH",
  "title": "调整出生日期分段得分",
  "reason": "业务要求提高 41-45 岁风险权重",
  "snapshotAfter": { }
}
```

服务端负责：

1. 加载当前生效规则 → `snapshotBefore`
2. 校验非 REGULATORY/locked
3. `RuleDiffService.diff` → `changes`
4. `baseVersion` 暂可不写死，**在 submit 时重新读取并锁定**（推荐）
5. `status=DRAFT`，填充 `maker.userId/username`（创建时），`submittedAt` 在 submit 时填写

**批准 `POST /api/change-requests/{id}/approve`：**

```json
{ "comment": "同意，符合风控策略" }
```

`comment` 可选。

**驳回 `POST /api/change-requests/{id}/reject`：**

```json
{ "comment": "得分上调依据不足，请补充说明" }
```

`comment` **必填**，否则 `400`。

### 5.3 旧写接口改造

| 旧接口 | 改造要求 |
|--------|----------|
| `PUT /api/rules/{id}` | **禁止直接生效**。实现选项：（1）删除或返回 `410/403` 并提示走变更单；（2）内部改为创建/更新 ChangeRequest 草稿。**推荐（1）+ 前端改调变更单 API** |
| `POST /api/rules`（若存在） | 同理改为 `RULE_CREATE` 变更单 |
| 字段 Schema 的 POST/PUT | Phase 2 改为 ChangeRequest；Phase 1 可暂留但文档标明技术债 |

### 5.4 批准时服务端逻辑（必须按此实现）

```text
approve(crId, checker):
  cr = load(crId)
  assert cr.status == PENDING_REVIEW
  assert checker hasAuthority RATING_CONFIG_CHECKER
  assert checker.userId != cr.maker.userId          // SoD → 403
  current = loadActiveRule(cr.targetId)
  assert current.configVersion == cr.baseVersion    // 否则 409
  assert not current.regulatory/locked for UPDATE   // 双保险
  // apply
  saveActive(cr.snapshotAfter with:
      configVersion = baseVersion + 1
      lastChangeRequestId = crId
      effectiveFrom = now
      effectiveBy = checker.username
  )
  saveRuleRevision(
      ruleId, snapshots, changes,
      changeRequestId = crId,
      changedBy = checker.username  // 或 maker+checker 均记录
  )
  cr.status = APPROVED
  cr.checker = { userId, username, reviewedAt=now, comment }
  // 如有规则缓存：evict
```

**submit 时：**

```text
submit(crId, maker):
  cr = load(crId)
  assert cr.status in (DRAFT, REJECTED)
  assert maker.userId == cr.maker.userId            // 仅本人可提交
  current = loadActive(cr.targetId)                 // CREATE 时无 current
  assert no other PENDING_REVIEW for same targetId
  cr.baseVersion = current.configVersion            // CREATE 可用 0
  refresh snapshotBefore from current               // 防草稿过期
  recompute changes = diff(before, after)
  cr.status = PENDING_REVIEW
  cr.maker.submittedAt = now
```

---

## 6. 安全与合规

1. **SoD**：`approve` 强制 `checker.userId != maker.userId` → `403`，文案明确。
2. **方法级鉴权**：`@PreAuthorize("hasAuthority('RATING_CONFIG_MAKER')")` / `hasAuthority('RATING_CONFIG_CHECKER')`（命名以实现约定为准）。
3. **幂等**：`approve`/`submit` 依赖状态机；重复 approve 已是 `APPROVED` 时返回当前态或 `409`，禁止二次 apply。
4. **审计不可改**：`change_requests` 进入 `APPROVED`/`CANCELLED` 后禁止改 `snapshot*`/`changes`；历史 revision 只追加。
5. **监管规则**：创建/更新变更单时若目标为 REGULATORY/locked → `403`。
6. **通知（标准流程，见 §6.1）**：提交须通知 Checker；批准/驳回须通知 Maker。
7. **时效（二期可选）**：`PENDING_REVIEW` 超 N 天 → `EXPIRED`。

### 6.1 通知设计（标准流程，非可选附属）

目标：Maker 提交后，Checker **能被提醒去审批**；Checker 决策后，Maker **能知道结果**。Checker **登录后**通过待办列表看到全部待审项（即使未点开通知）。

| 事件 | 触发点 | 通知对象 | 内容要点 |
|------|--------|----------|----------|
| `CHANGE_SUBMITTED` | submit → `PENDING_REVIEW` | 持有 Checker authority 的用户（或企业通知频道） | 单号、标题、Maker、提交时间、深链到详情 |
| `CHANGE_APPROVED` | approve 成功 | 该单 Maker | 已生效、Checker、意见（若有） |
| `CHANGE_REJECTED` | reject | 该单 Maker | 驳回原因（必填 comment）、深链回编辑 |
| `CHANGE_WITHDRAWN` | withdraw（可选） | 原待办可见范围 | 单已撤回，待办消失 |

**通道分层（规划默认）：**

| 优先级 | 通道 | 说明 |
|--------|------|------|
| **P0（本期必达）** | **站内待办 + 未读角标** | Checker 登录后「待审批」列表即权威来源；导航显示待办数量 |
| **P0（本期必达）** | **站内通知中心** | 写入 `notifications`（或等价）供铃铛拉取；与变更单关联 |
| **P1** | 邮件 / 企业 IM | 对接行内邮件或企微/钉钉；**仅发事件载荷**，收件人解析可交给通知网关；本系统不实现 AD 查人 |
| **P2** | Webhook | 供外部工单系统订阅 |

**本系统通知边界：**

- **要做：** 定义通知事件、站内通知持久化、待办 API、前端铃铛/角标、（可选）调用外部通知 API 的出站适配接口。  
- **不做：** SSO 如何按 AD 组解析「有哪些 Checker 邮箱」——若 P1 邮件需要收件人列表，由 **SSO/通讯录服务** 或配置的通知组提供；本系统可只发「广播给 Checker 角色」事件。

**站内通知文档示意：**

```json
{
  "_id": "ntf_...",
  "type": "CHANGE_SUBMITTED",
  "changeRequestId": "cr_...",
  "title": "待审批：调整出生日期分段得分",
  "recipientUserId": null,
  "audience": "AUTHORITY_CHECKER",
  "readBy": [],
  "createdAt": "..."
}
```

`audience=AUTHORITY_CHECKER`：所有持 Checker authority 的用户登录后可见；`CHANGE_APPROVED/REJECTED` 则 `recipientUserId=maker.userId`。

---

## 7. 前端交互

### 7.1 Maker

1. 规则编辑页：编辑内容写入/更新 **变更单草稿**，不直接 `PUT /api/rules/{id}`。
2. 操作：「保存草稿」「提交复核」。
3. 提交前展示 diff（复用/对齐现有 `RuleHistoryPanel` 对比能力）。
4. 「我的变更单」列表：`DRAFT` / `PENDING_REVIEW` / `REJECTED` / `APPROVED`。
5. 驳回后可编辑 `snapshotAfter` 再提交；站内通知提示「已被驳回」。
6. 批准后通知提示「已生效」。

### 7.2 Checker（登录后待审批）

1. **登录后入口：** 持 Checker authority 时，导航固定「待审批」；可默认进入待办或显示角标数量。  
2. **待办列表：** `GET .../pending` 或 `pendingForMe=true`，按 `submittedAt` 升序；展示标题、类型、Maker、提交时间。  
3. 详情：before/after、结构化 `changes`、Maker `reason`。  
4. 「批准」「驳回」（驳回弹窗必填意见）→ 触发对 Maker 的结果通知。  
5. 自己提交的单**不出现**在可批列表（以后端过滤为准）。  
6. 站内通知铃铛：未读 `CHANGE_SUBMITTED` 可一键跳转详情。

### 7.3 生效配置页

- 标注：`当前生效版本 v{configVersion}`。
- 若该规则存在 `PENDING_REVIEW` 变更单，显示提示条：「存在待复核变更」。

### 7.4 路由建议

| 路径 | 页面 |
|------|------|
| `/rules/:type` | 生效规则查看 + 发起变更入口 |
| `/change-requests` | 我的变更单 / 全部（按 authority） |
| `/change-requests/pending` | **Checker 待审批（登录后核心入口）** |
| `/change-requests/:id` | 详情与审批操作 |
| `/notifications` | 站内通知中心（可选独立页） |

---

## 8. 评级引擎侧影响

| 组件 | 要求 |
|------|------|
| `RuleResolver` | 只加载 ACTIVE ruleset 下已生效规则文档 |
| `StrategyStore.updateRule` | **仅允许** `ChangeRequestService.approve`（或包级/内部方法）调用；Controller 层不可再直接暴露无审批写 |
| `preview` / `evaluate` | 始终基于生效规则；二期可选「按某 PENDING 变更试算」 |
| 缓存 | 若启用 `rating.cache`，批准后必须失效相关 ruleset 缓存 |

---

## 9. 代码落点（本仓库）

| 现有位置 | 改造 |
|----------|------|
| `service/RuleManagementService.saveRule` | 改为创建/更新 ChangeRequest，或删除并由 `ChangeRequestService` 替代 |
| `persistence/StrategyStore.updateRule` | 收紧为审批 apply 专用 |
| `persistence/model/RuleDocument` | 增加 `configVersion` 等字段；`DataInitializer` 种子设 `configVersion=1` |
| `persistence/model/RuleRevisionDocument` | 增加 `changeRequestId` |
| 新建 `persistence/model/ChangeRequestDocument` | + Repository |
| 新建 `service/ChangeRequestService` | 状态机 + SoD + apply |
| 新建 `api/ChangeRequestController` | REST |
| `api/AuthController` + JWT | 多账号与 **authorities**（模拟 SSO） |
| `config/SecurityConfig` | 按路径/方法 **authority** 控制 |
| 新建通知模型/服务 | 站内通知 + 待办角标；出站适配可选 |
| `frontend` | 变更单 + **待审批页** + 通知铃铛 |

包名建议：`com.bank.rating.service.ChangeRequestService`、`com.bank.rating.api.ChangeRequestController`、`com.bank.rating.persistence.model.ChangeRequestDocument`。

---

## 10. 实施方案（分期）

### Phase 0 — 准备（0.5–1 天）

- [ ] 扩展登录：演示账号 + JWT `userId` + **`authorities[]`**（模拟 SSO 已映射 AD 组）
- [ ] `SecurityConfig` / `@EnableMethodSecurity` 按 authority 鉴权
- [ ] `RuleDocument.configVersion` 字段 + 种子数据回填 `1`
- [ ] 确认 `RuleDiffService` 可对 domain `Rule` 或快照 Map 产出 `changes`
- [ ] **文档冻结** authority 清单（§1.1.1）；SSO/AD 映射由外部负责

### Phase 1 — P0 规则变更复核 + 待办 + 站内通知（核心）**【推荐首期交付】**

- [ ] `ChangeRequestDocument` + Repository + 索引：`(targetId, status)`、`(status, maker.submittedAt)`
- [ ] `ChangeRequestService`：create/update/submit/withdraw/cancel/approve/reject
- [ ] Controller + DTO + 全局异常：`403` SoD、`409` 版本冲突/重复 PENDING
- [ ] 禁用直接生效的 `PUT /api/rules/{id}`
- [ ] 批准时 apply + 写 `rule_revisions`（含 `changeRequestId`）
- [ ] **Checker 待办 API + 前端待审批页（登录可见）**
- [ ] **站内通知：submit → Checker；approve/reject → Maker；导航角标**
- [ ] 前端：草稿、提交、待办、批准/驳回、diff
- [ ] 测试用例见 §11

### Phase 2 — 得分映射 + 字段 Schema（约 2–3 天）

- [ ] 扩展 `requestType` / `targetType`
- [ ] 通用变更单详情 UI + 分类型 renderer
- [ ] Schema/ScoreMapping 写接口改道

### Phase 3 — 增强（按需）

- [ ] 邮件 / 企业 IM 出站（收件人由外部通讯录/SSO 提供）
- [ ] 审批超时自动过期
- [ ] 双 Checker 会签
- [ ] 紧急通道 `EMERGENCY` + 强制事后补审
- [ ] PENDING 变更试算
- [ ] 按客户类型 / 审批人池分流（仍不实现 AD 映射本身）

---

## 11. 验收标准（Phase 1 必须全部通过）

1. Maker 修改规则并保存草稿后，未批准前 `GET /api/rulesets/{type}/effective` 与 `preview` **仍为旧配置**。
2. Checker 批准后，effective / preview / evaluate **立即**反映新规则，且 `configVersion` +1。
3. Maker 调用 approve 自己的单 → **403**。
4. 同一 `targetId` 已有 `PENDING_REVIEW` 时再次 submit → **409**。
5. 批准时若生效 `configVersion` 已变 → **409**，且生效库不被错误覆盖。
6. `locked` / `REGULATORY` 规则无法创建 UPDATE 类变更单 → **403**。
7. 每笔生效变更可追溯：`lastChangeRequestId` + maker/checker + `changes` + `rule_revisions.changeRequestId`。
8. 驳回必须有 `comment`；驳回后生效库不变。
9. **无 `RATING_CONFIG_CHECKER` 无法访问待办/approve；无 MAKER 无法 submit。**
10. **Checker 登录后待审批列表可见他人 `PENDING_REVIEW`；提交产生站内通知；批准/驳回后 Maker 收到结果通知。**
11. **鉴权只依赖 token 中的 authority，不查询 AD。**

---

## 12. 实现时注意的坑

1. **submit 时重算 `snapshotBefore` 与 `baseVersion`**，不要信任长时间停留的草稿 before。
2. **`snapshotAfter` 校验**：字段合法性可复用 `RuleValidationService`；校验失败不允许 submit。
3. **CREATE 规则**：无 before；`baseVersion=0`；approve 时 insert；注意 ruleset 的 `ruleIds` 同步追加。
4. **DISABLE**：`snapshotAfter.enabled=false` 或专用 `RULE_DISABLE`；不要物理删除（审计友好）。
5. **ADMIN 双 authority**：仍受 SoD 约束；不要用 ADMIN 绕过 approve。
6. **Mongo 事务**：approve 涉及多集合写入，建议使用 Spring Data Mongo 事务（需 replica set）或「先写生效再更新 CR，失败可补偿」的明确顺序并打错误日志；本地 demo 单机 Mongo 可能无事务，实现时在注释中说明降级策略。
7. **前端**：彻底移除「保存即生效」文案与 API 调用，避免误导。
8. **勿在本服务查 AD**；缺 authority 即拒绝，由 SSO 侧排查组映射。

---

## 13. 最小领域对象一览（实现清单）

```
ChangeRequest
  id, requestType, targetType, targetId, customerType
  status, title, reason
  baseVersion
  snapshotBefore, snapshotAfter, changes[]
  maker { userId, username, submittedAt }
  checker { userId, username, reviewedAt, comment }
  createdAt, updatedAt

Notification (站内)
  id, type, changeRequestId, title, audience | recipientUserId, readBy[], createdAt

Rule (生效, 扩展)
  ...existing...
  configVersion, lastChangeRequestId, effectiveFrom, effectiveBy

RuleRevision (扩展)
  ...existing...
  changeRequestId
```

---

## 14. 给实现 AI 的执行顺序（建议）

1. 扩展 Auth（多用户 + **authorities** + JWT claims；不实现 SSO/AD）。
2. 扩展 `RuleDocument` / `RuleRevisionDocument` + DataInitializer。
3. 实现 `ChangeRequestDocument` + Repository + Service 状态机。
4. 实现站内通知 + pending 列表 API。
5. 实现 Controller；改造/禁用 `PUT /api/rules/{id}`。
6. 前端：待审批页、通知角标、Rules 改道变更单。
7. 按 §11 写集成测试或手工验收清单并自测。

---

## 15. 总结

对本分类分级系统，**标准 Maker-Checker = Authority 鉴权 + 变更单 + 状态机 + 职责分离 + 批准后生效 + 通知与待办**，而不是「改完记日志」。

| 外部（SSO） | 本系统 |
|-------------|--------|
| AD 组 → Maker/Checker 映射 | 只定义并校验 `RATING_CONFIG_*` authority |
| 用户身份签发 | 变更单、SoD、待审批队列、站内通知 |

**首期交付（推荐）：** Phase 0 + Phase 1 — 规则 `RULE_*` 复核 + Checker 登录待办 + 站内通知；复用 `RuleDiffService` 与 `rule_revisions`；禁止直接 `PUT` 生效。
