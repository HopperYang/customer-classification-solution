# 客户分类分级规则引擎

银行客户风险评级系统：可配置规则 + 自研规则引擎 + CEP 持久化。

## 架构

```
React 前端 (5173) → Spring Boot 评级服务 (8080) → CEP 服务 (8081) → MongoDB (27017)
```

- **rating-service**：规则引擎、评级 API、JWT 鉴权，不直连 MongoDB
- **cep-service**：规则与评级结果 CRUD，唯一 MongoDB 访问方
- **frontend**：规则编辑、校验、试算预览

## 快速启动

### 1. 启动 MongoDB

```bash
docker compose -f docker-compose.demo.yml up -d mongodb
```

### 2. 启动 CEP 服务

```bash
cd backend/cep-service
mvn spring-boot:run
```

### 3. 启动评级服务

```bash
cd backend/rating-service
mvn spring-boot:run
```

### 4. 启动前端

```bash
cd frontend
npm install
npm run dev
```

访问 http://localhost:5173 ，登录账号 `admin` / `admin123`

## 一键 Docker（可选）

```bash
docker compose -f docker-compose.demo.yml up --build
```

## 主要 API

| 服务 | 路径 | 说明 |
|------|------|------|
| rating | `POST /api/auth/login` | 登录 |
| rating | `GET /api/rulesets/{type}/effective` | 生效规则（含继承合并） |
| rating | `POST /api/v1/rules/validate` | 规则校验 |
| rating | `POST /api/v1/rating/preview` | 试算（不落库） |
| rating | `POST /api/v1/rating/evaluate` | 正式评级（写 CEP） |
| cep | `GET /v1/classification-categories` | 分类规则列表（与 classification-category.json 一致） |
| cep | `GET /v1/field-schemas` | 字段元数据 |
| cep | `POST /v1/rating-records` | 评级结果落库 |

## 文档

- [需求说明](requirements.md)
- [技术设计](docs/TECHNICAL_DESIGN.md)
- [Mock 数据与规则说明](docs/MOCK_DATA.md)

## 技术栈

- 后端：Java 17, Spring Boot 3.2, 自研 JSON AST 规则引擎
- 前端：React 19, TypeScript, Vite, Zod
- 数据：MongoDB（经 CEP 访问）
