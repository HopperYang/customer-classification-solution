# 实现方案与实施步骤

| 项目 | 说明 |
|------|------|
| 版本 | v2.0 |
| 日期 | 2026-07-22 |
| 状态 | **实施中**（步骤 0～7 主功能已落地；需重置 Mongo 验证种子） |
| 依据 | [`SCHEME_PLAN.md`](SCHEME_PLAN.md)、[`BUSINESS_REQUIREMENTS.md`](BUSINESS_REQUIREMENTS.md)、[`maker-checker-design.md`](../maker-checker-design.md)、[`GRADE_LEVEL_SCHEMA.md`](GRADE_LEVEL_SCHEMA.md) |

---

## 1. 目标架构（落地形态）

```mermaid
flowchart TD
  facts[客户事实含customerType与身份证等] --> force[BR-005 强制定级]
  force -->|命中短路| grade[gradeCode]
  force -->|未命中| derive[派生事实如异地开户 BR-006]
  derive --> scoreRules[统一规则集 BR-002~004/006]
  scoreRules --> total[totalScore]
  total --> map[H4 按customerType分到等级 BR-009]
  map --> grade
  grade --> limits[H5 等级额度 BR-001]
  limits --> out[评级结果]
  meta[元数据中心 BR-008] --> scoreRules
  meta --> map
  meta --> limits
  meta --> force
  mc[Maker-Checker BR-007] --> meta
  mc --> scoreRules
```

| 层 | 实现要点 |
|----|----------|
| 元数据 | Mongo 集合 + 元数据中心 UI（H1～H5） |
| 规则 | **单一生效规则集**（取消 RETAIL/PRIVATE 规则分轨） |
| 引擎 | 先强制短路 → 派生 → 累加计分 → 按类型映射等级 → 查额度 |
| 权限 | JWT/`authorities` 含 `RATING_CONFIG_*`；SSO/AD 映射外置 |
| 变更 | 写路径经 ChangeRequest；批准后 apply |

---

## 2. 需求 → 实现映射

| BR | 实现落点 | 仓库现状 | 改造要点 |
|----|----------|----------|----------|
| BR-001 | `risk_level_configs` / H5 | 已有种子与 API | 对齐业务 JSON；额度只从此表解析 |
| BR-002 | 职业主数据 H3 + `ENUM_SCORE_RULE` | 字段 enum + 枚举规则已有 | 职业列表上收元数据中心；规则页只改分 |
| BR-003 | `THRESHOLD_RULE` | 已有分段 | 年龄/年收入字段 Key 与 UI 分段表 |
| BR-004 | 域名得分表 `ENUM_SCORE_RULE` | `email`→`emailDomain` 派生 | 规则页域名表；默认 gmail=1 / 163=2 / qq=2；可增删 |
| BR-005 | `BLACKLIST_RULE` + `FORCE_RISK_LEVEL` | 引擎已支持短路 | 特殊城市/监管规则均可在系统内改强制等级；提交 Maker-Checker |
| BR-006 | 派生 `isRemoteAccountOpening` | 无专用派生 | 身份证前四位 vs 开户 `cityCode`；再 ENUM/条件计分 |
| BR-007 | ChangeRequest + 通知 + 待办 | 设计已有、代码未做 | 见 `maker-checker-design.md` |
| BR-008 | 元数据中心路由/页 | 字段/等级分散 | 新建 H1～H5 聚合 UI + API |
| BR-009 | 单一规则集 + H4 按类型 | 仍有 BASE/RETAIL/PRIVATE 规则继承 | **废弃规则分轨**；`score_mappings` 按 `customerType` 查 |

---

## 3. 数据模型（实现约定）

| 集合 / 资源 | 主键 / 关键字段 | 说明 |
|-------------|----------------|------|
| `cities`（H1） | `cityCode`（4 位，≡ 身份证前四位） | 民政部地名库 [发布页](https://dmfw.mca.gov.cn/XzqhVersionPublish.html)；脚本取前四位去重 |
| `branches`（H2） | `mscode` | **已确认五字段**：`branchName`、`cityCode`（关联 H1）、`address`、`businessHours`（首期文本） |
| `occupations` 或字段 enum（H3） | `code` | 职业列表；得分在规则 `enumScores` |
| `score_mappings`（H4） | `(customerType, min, max)` | RETAIL / PRIVATE 两套区间 → `gradeCode` |
| `risk_level_configs`（H5） | `gradeCode` | 转账额度等 |
| `rules` + 单一 `rule_sets` | ruleId | 生效配置；带 `configVersion`（MC 后） |
| `change_requests` | crId | Maker-Checker |
| `notifications` | ntfId | 站内通知 |

评级输入至少：`customerType`、身份证号（或户籍前四位）、开户城市码、年龄、年收入、职业、性别、邮箱，以及强制定级所需事实。

---

## 4. 引擎处理顺序（实现必须遵守）

1. 加载生效规则（**统一规则集**，与客户类型无关）  
2. **BR-005**：若命中强制定级 → 写 `gradeCode`、标记 forced、**停止**后续计分  
3. 否则：派生 BR-006（前四位比较）→ 执行 ENUM / THRESHOLD / SCORE 等 → `totalScore`  
4. **BR-009**：`(customerType, totalScore)` 查 H4 → `gradeCode`  
5. 查 H5 → 额度写入结果  
6. 返回：分（或强制标记）、等级、额度、命中明细  

---

## 5. 实施步骤（推荐顺序）

### 步骤 0 — 开工准备（0.5～1 天）

- [x] 评审冻结 BR-001～009（缺省分/邮箱命中策略等可用默认并标注）  
- [x] 约定 authority：`RATING_CONFIG_MAKER` / `CHECKER` / `VIEWER` / `ADMIN`  
- [x] 演示账号注入 authorities（模拟 SSO）：admin / maker / checker  
- [x] 建立本实施清单的迭代看板（按下列步骤拆任务）  

### 步骤 1 — 评级主路径对齐 BR-009 / BR-001（2～3 天）

**目标：** 同一事实、不同 `customerType` → 同分、可不同等级。

- [x] 规则解析改为**单一生效规则集**（`RuleResolver` 只加载 BASE；前端去掉规则分轨 Tab）  
- [x] `score_mappings` 按 `customerType` 查询；种子零售/私行同分段不同等级（10–20）  
- [x] `evaluate` / `preview` 输出含 `customerType`、`gradeCode`、额度  
- [x] 单元测试：`RuleResolverTest`、`SameScoreDifferentGradeTest`、`JwtServiceTest`、`DemoUserStoreTest`  
- [ ] 本地验收：重置 Mongo 后试算零售/私行同分不同级（需 `docker compose ... down -v` 清旧种子）  

### 步骤 2 — 元数据中心骨架 + H3/H4/H5（3～4 天）

**目标：** BR-008 专页可浏览/维护职业、分→等级、等级额度。

- [x] 前端路由：`/metadata`（Tab：城市 / 支行 / 职业 / 分→等级 / 等级额度）  
- [x] H5：元数据中心可编辑非锁定等级  
- [x] H4：按客户类型切换维护区间表  
- [x] H3：职业列表维护  
- [x] 写接口暂可直写（规则写路径已走变更单）  

### 步骤 3 — 城市 H1 + 异地开户 BR-006（2～3 天）

- [x] `cities-seed.json`：民政部地名库前四位城市种子 + 导入（`scripts/fetch_mca_cities.py`）
- [x] `cities` API + 元数据 Tab 检索  
- [x] `CustomerFactEnricher` 派生异地开户  
- [x] 种子规则 `rule_remote_open`  
- [x] 单元测试 `CustomerFactEnricherTest`  

### 步骤 4 — 支行 H2（1～2 天，可与步骤 3 并行）

- [x] `branches` 模型五字段  
- [x] CRUD + 元数据 Tab  
- [x] 样例支行种子  

### 步骤 5 — 评分规则配置体验 BR-002～004（2～3 天）

- [x] 既有枚举/分段编辑器保留；规则提交走复核  
- [x] 邮箱域名得分表 `rule_email_domain`（gmail=1 / 163=2 / qq=2，可增删域名）  
- [x] 试算表单增加身份证/开户城市/邮箱  

### 步骤 6 — 强制定级配置 BR-005（2 天）

- [x] 种子 `rule_special_city_force`（示例城市 6501/5401 → R3_HIGH 短路）  
- [x] 可通过统一规则页编辑（提交复核后生效）  
- [x] 专用「特殊城市名单」可视化编辑器（元数据中心 → 特殊城市强制；提交走 Maker-Checker）  

### 步骤 7 — Maker-Checker + 通知 BR-007（4～6 天）

- [x] `change_requests` + 规则 PUT→待审（202）  
- [x] SoD；前端 `/pending` 待办  
- [x] 站内通知 API  
- [x] 规则提交复核文案  
- [ ] 元数据写路径尚未全部收口到变更单（规则与特殊城市优先；城市/支行/职业/映射仍直接写）  
- [x] 铃铛角标 UI（顶栏通知 + 未读角标，跳转待审批）  

### 步骤 8 — 联调验收与文档收口（1～2 天）

- [ ] 按 §6 验收清单跑通试算与正式评级  
- [x] 更新 `MOCK_DATA.md` / 样例客户（去掉「靠私行规则加分」的预期，改为同分不同映射）  
- [x] `TECHNICAL_DESIGN.md` 标注规则继承模型已废弃（或改写为单一规则集）  

---

## 6. 验收清单（实施完成标准）

- [x] 等级额度仅来自 H5；与业务 JSON 一致  
- [x] 单一规则集；无零售/私行规则分轨  
- [x] 同分段零售/私行可映射不同等级（BR-009）  
- [x] 枚举可扩展、可只改分；分段可改边界/段分  
- [x] 邮箱模式可配置得分  
- [x] 异地开户：前四位比较后计分、不短路  
- [x] 特殊城市/监管专项：强制定级并短路（含专用编辑器）  
- [x] 元数据专页含 H1～H5（城市为公开区划前四位）  
- [x] 支行含：名称、城市、详细地址、mscode、营业时间（文本；首期不结构化）  
- [x] Maker 未批准不生效；Checker 登录见待办；站内通知闭环（含顶栏角标）  
- [x] 鉴权只认 authority，不查 AD  
- [x] 组合条件得分：`COMPOSITE_SCORE_RULE`（年龄×职业等多字段行表，首条命中加分）  
- [x] 年龄由出生日期（或身份证）按当前日派生周岁后再参与分段/组合规则  

---

## 7. 明确不做 / 延后

| 项 | 说明 |
|----|------|
| SSO/AD 组同步 | 外置；本系统只消费 authority |
| 邮件/企微通知 | 步骤 7 后可选 P1 |
| 一城一强制等级 | 首期名单共享同一强制等级 |
| 营业时间结构化 | 首期纯文本 |
| 双 Checker 会签 / 紧急通道 | 见 MC 设计 Phase 3 |

---

## 8. 建议工期（合计约 3～4 周，1 人全栈参考）

| 步骤 | 参考 |
|------|------|
| 0～1 | 3～4 天 |
| 2～4 | 6～9 天 |
| 5～6 | 4～5 天 |
| 7～8 | 5～8 天 |

并行：前端元数据页与后端集合可两人拆分；步骤 7 建议规则写路径稳定后再做。

---

## 9. 当前状态

**步骤 0～7 主路径已实现**（元数据中心、异地开户、支行、强制定级种子、Maker-Checker 规则审批）。  
请重置 Mongo 后重启服务验证：`docker compose -f docker-compose.demo.yml down -v && ... up -d mongodb`。  
账号：`admin`/`maker`/`checker`（见登录页）。
