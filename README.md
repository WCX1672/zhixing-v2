# zhixing-v2 · 知行课堂（重构版）

在线教育平台的二次架构：**业务服务（Java）不直连大模型，统一经 AI 中台（Python）接入**。
本工程是对原 `ac-1.0` 工程的重构实现，目标是「同一套业务语义 + 干净的工程约束」。

## 与原项目的差异

| 维度 | 原项目 | 本项目 |
|---|---|---|
| 配置 | 内网 IP、密码、RSA 私钥写在仓库里 | 全部走环境变量，仓库只有 `.env.example` |
| 本地启动 | 必须导入虚拟机（Nacos/MySQL/Redis/ES） | 默认零依赖：H2(MySQL 模式) + SQLite，`mvn` 即可跑；另提供全量容器编排 |
| SSE 协议 | 裸数字事件码 1001/1002/1003 | 带 `traceId/seq/event` 的信封，契约唯一来源 `contracts/` |
| 注册中心 | Nacos 强依赖 | 本地静态路由；`docker` profile 启用 Nacos 服务发现，网关改 `lb://` 路由 |
| 异步链路 | 直接调 MQ / 定时任务 | 领域事件走 RabbitMQ：交换机/队列/死信统一声明，`zx.mq.enabled` 控制开关 |
| 会话存储 | MySQL(标题) + Postgres(记忆) 双写 | AI 中台单点持有会话与记忆（SQLite/Postgres 可切） |
| 模型接入 | 硬编码 DashScope | Provider 抽象：`mock` 与 `openai` 可切，无 Key 也能跑通全链路 |
| 下单 | 一句话即下单扣费 | 两段式：`预下单 → 用户确认 → 提交`，订单号存在图状态里 |
| 学习进度 | 心跳直接写库 | 接口抽象 + 延迟合并落库：进程内 / Redis（Hash + ZSet）两套实现，按 profile 切换 |
| 知识库 | 依赖 Elasticsearch | SQLite FTS5 + 中文二元切分，零外部依赖，检索结果带出处 |
| 测试 | 1 个测试类 | 契约测试（jsonschema）+ 意图路由 + 两段式下单 + 检索测试 |
| 营销 | 优惠券与交易耦合 | 独立优惠券域：库存原子扣减（内存 CAS / Redis Lua）+ 异步落库，下单带券试算、支付事件核销 |
| 激励 | 无积分体系 | 互动域：点赞计数缓存（内存 / Redis）、积分流水按业务单号幂等、周/月/总排行榜（SQL 聚合 / Redis ZSet） |
| 后台 | 无管理端 | 管理端 BFF 聚合课程/优惠券/用户/订单，BFF 与各域 `AdminGuard` 双重鉴权 |

## 目录

```
zhixing-v2/
├─ contracts/            # 跨语言契约（SSE 事件、错误码）
├─ backend/              # Java 21 · Spring Boot 3.3 · 9 个服务 + 1 个事件模块
│  ├─ zx-common/         # 统一响应、异常、JWT、用户上下文、AdminGuard、TraceId
│  ├─ zx-mq/             # 领域事件契约 + RabbitMQ 拓扑（交换机/队列/死信）
│  ├─ zx-gateway/        # 网关 :8080（限流 + 静态路由 / lb:// 路由）
│  ├─ zx-user/           # 认证与用户 :8081
│  ├─ zx-course/         # 课程 :8082
│  ├─ zx-aigc/           # AI 接入层（SSE 代理）:8083
│  ├─ zx-learning/       # 学习域：课表、播放进度 :8084
│  ├─ zx-trade/          # 交易域：预下单、下单、订单 :8085
│  ├─ zx-coupon/         # 优惠券域：领券（内存扣库存 + 异步落库）、核销 :8086
│  ├─ zx-interaction/    # 互动域：点赞、积分、排行榜 :8087
│  └─ zx-admin/          # 管理端 BFF：聚合 + 双端鉴权 :8088
├─ agent-center/         # Python · FastAPI + LangGraph · AI 中台 :8090
├─ rag/                  # Python · SQLite FTS5 检索服务 :8091（+ docs 知识文档）
├─ scripts/              # check-all.sh 一键校验、smoke_e2e.py 端到端冒烟
├─ web/                  # Vue3 + Vite5 + TS · 用户端 :5173（容器内由 Nginx 托管 :80）
├─ deploy/               # 容器部署：MySQL 初始化 SQL、部署与运维文档
└─ docker-compose.yml    # 全量编排：网关/业务服务/AI 中台/前端 + MySQL/Redis/RabbitMQ/Nacos
```

## 快速开始（零外部依赖）

```bash
cp .env.example .env

# 1) AI 中台
cd agent-center
python -m venv .venv && .venv/Scripts/pip install -e ".[dev]"
.venv/Scripts/python -m uvicorn app.main:app --port 8090

# 2) 知识库检索服务（复用 AI 中台的虚拟环境）
cd rag
../agent-center/.venv/Scripts/python -m uvicorn app.main:app --port 8091

# 3) 后端（IDEA 里直接启动 9 个 Application，或）
cd backend && mvn -q -DskipTests package
java -jar zx-user/target/zx-user-2.0.0.jar
java -jar zx-course/target/zx-course-2.0.0.jar
java -jar zx-learning/target/zx-learning-2.0.0.jar
java -jar zx-trade/target/zx-trade-2.0.0.jar
java -jar zx-coupon/target/zx-coupon-2.0.0.jar
java -jar zx-interaction/target/zx-interaction-2.0.0.jar
java -jar zx-admin/target/zx-admin-2.0.0.jar
java -jar zx-aigc/target/zx-aigc-2.0.0.jar
java -jar zx-gateway/target/zx-gateway-2.0.0.jar

# 4) 前端
cd web && npm i && npm run dev
```

打开 `http://localhost:5173`：学员账号 `13800000001 / 123456`，讲师（可进管理端）`13900000001 / 123456`。

## 生产部署（容器）

```bash
cp .env.example .env          # 至少改掉 ZX_JWT_SECRET / AGENT_JWT_SECRET / 各中间件密码
docker compose up -d --build  # 首次会构建 10 个 Java 镜像 + AI 中台 + rag + 前端
docker compose ps             # 等所有服务 healthy
```

打开 `http://localhost`（Nginx 托管前端，`/api` 反代到网关）。

容器内的技术栈与本地默认 profile 的差别：

| 能力 | 本地默认 | 容器（`SPRING_PROFILES_ACTIVE=docker`） |
|---|---|---|
| 数据库 | H2 内存库 | MySQL 8（每域一个库，`deploy/mysql/init` 建库，JPA 建表） |
| 券库存 | 进程内 CAS | Redis + Lua 原子扣减 / 回补 |
| 领券落库、学习进度 | 进程内 DelayQueue | Redis Hash + ZSet 延迟队列，多实例共享、重启不丢窗口 |
| 点赞计数、排行榜 | 进程内 Map / SQL 聚合 | Redis 计数 Key、周/月/总 ZSet |
| 网关限流 | 内存令牌桶 | Redis 共享令牌桶（Lua） |
| 服务发现 | 静态 `http://localhost:端口` | Nacos 注册 + 网关 `lb://服务名` |
| 跨域联动 | 同步 HTTP | RabbitMQ 事件（学完课时 / 订单支付），死信队列兜底 |
| 观测 | 日志 | `/actuator/health`、`/actuator/prometheus` |

启动顺序、账号、常见问题见 [deploy/README.md](deploy/README.md)。

## 端口

| 服务 | 端口 |
|---|---|
| web | 5173 |
| gateway | 8080 |
| user | 8081 |
| course | 8082 |
| aigc | 8083 |
| learning | 8084 |
| trade | 8085 |
| coupon | 8086 |
| interaction | 8087 |
| admin | 8088 |
| agent-center | 8090 |
| rag | 8091 |
| web（容器） | 80 |
| mysql / redis / nacos / rabbitmq | 3306 / 6379 / 8848 / 5672（管理台 15672） |

### 网关路由

| 前缀 | 目标 | 说明 |
|---|---|---|
| `/us/**` | user | 登录、我的信息、用户列表（管理端） |
| `/cs/**` | course | 课程列表/详情、课程管理（管理端） |
| `/ls/**` | learning | 课表、进度上报、学习概览 |
| `/ts/**` | trade | 预下单、支付、订单 |
| `/cp/**` | coupon | 可领券、领券、我的券、试算、核销、券模板管理 |
| `/it/**` | interaction | 点赞、我的积分、积分明细、排行榜 |
| `/ar/**` | admin | 管理端 BFF 统一入口（需 TEACHER/ADMIN 角色） |
| `/ais/**` | aigc | SSE 对话代理 |

## 一键校验

```bash
scripts/check-all.sh          # 契约测试 + 检索测试 + 召回评估 + mvn package + npm build
scripts/check-all.sh --smoke  # 额外跑端到端冒烟（需本地服务已启动）
```

## 配置

所有可调项见 `.env.example`。关键几项：

- `LLM_PROVIDER=mock|openai`：`mock` 用规则+模板，无需 API Key；`openai` 走任意 OpenAI 兼容端点。
- `SPRING_PROFILES_ACTIVE=local|docker`：默认（local）用 H2 + 进程内缓存，零依赖即可跑；`docker` 切 MySQL / Redis / RabbitMQ / Nacos。
- `ZX_MQ_ENABLED=true|false`：是否启用 RabbitMQ 事件链路（`docker` profile 下默认 true，本地默认 false 走同步 HTTP）。
- `ZX_RATE_LIMIT_BACKEND=memory|redis`：网关限流令牌桶放在进程内还是 Redis。
- `ZX_JWT_SECRET`：业务侧 Token 签名密钥，生产必须替换。

## 分阶段计划

- **P0 基座**：契约、配置、错误码、TraceId（已完成）
- **P1 主链路**：登录 → 会话 → 意图路由 → 工具调用 → SSE 流式 → 前端渲染（已完成）
- **P2 业务域与检索**：学习域（进度缓存 + 异步落库）、交易域（两段式下单）、RAG 检索（FTS5 + 出处）、工程治理（StopStore 抽象 / 契约测试 / 一键校验）（已完成）
- **P3 增强**：混合检索（关键词 + 哈希向量，RRF 融合 + 轻量重排）、检索评估闭环（Recall@k / MRR 阈值）（已完成）
- **P4 治理**：网关令牌桶限流（429 统一响应）、Prometheus 文本指标、工具调用审计（已完成）
- **P5 营销与运营**：优惠券域（领券防超卖 + 交易带券试算/核销 + AI 领券意图）、
  互动域（点赞计数、积分流水幂等、排行榜）、管理端 BFF 与 `/admin` 页面组（已完成）
- **P6 生产化部署**：MySQL 8 / Redis 7 / RabbitMQ 3.13 / Nacos 2.4 全量容器编排，
  Redis 化库存与进度、排行榜、网关限流，事件驱动跨域联动，Nginx 托管前端（已完成）

## 运维接口

| 接口 | 说明 |
|---|---|
| `GET :8090/health` | 存活与当前模型 Provider |
| `GET :8090/ops/metrics` | Prometheus 文本（HTTP/对话/SSE/工具调用计数与耗时直方图） |
| `GET :8090/ops/audit?limit=20` | 工具调用审计（需 AI 中台租户 Token） |
| `GET :8091/search?q=&topK=&mode=hybrid\|keyword\|vector` | 知识库检索，`mode` 用于对比不同召回策略 |
| `POST :8091/reindex` | 强制重建知识库索引 |
| `GET :8080/actuator/health` | 各服务健康检查（容器 healthcheck 使用） |
| `GET :8080/actuator/prometheus` | Prometheus 指标（每个 Java 服务都暴露） |
| 网关 429 | 触发限流时返回 `{"code":429,"message":"请求过于频繁，请稍后再试"}` |

## 关键设计取舍

- **下单不能由模型一把梭**：`pre_place_order` 只锁定价格并返回订单号，订单号写进 LangGraph 图状态（checkpointer 持久化）；
  用户下一轮说「确认支付」时由 `intent_node` 直接路由到 `confirm` 节点，模型没有机会跳过确认。
- **进度是「可重报」数据**：写入缓存并用延迟队列 2s 合并落库，宁可丢一次上报，也不让播放心跳变成同步写库。
  本地是进程内 `DelayQueue`，容器内换成 Redis（Hash 存最新进度 + ZSet 存到期时间），实例重启不丢窗口、多实例也能互查。
- **工具失败不影响对话**：所有工具都经 `ToolRegistry` 调用，失败转成 SSE `text` 提示后继续作答，不中断流；
  同时写一条审计（工具名/会话/耗时/状态），失败原因不会只剩一句「服务不可用」。
- **检索先保召回再谈语义**：FTS5 关键词召回 + 特征哈希向量召回用 RRF 融合，再用「查询词覆盖度 + 标题命中」微调排序；
  评估集固定 10 条问题，MRR 低于 0.8 直接让 CI 失败，避免调检索把效果调坏。
- **限流放在网关**：按客户端 IP 令牌桶（默认突发 120、稳态 20 QPS），过载在入口被挡住，不会放大到下游六个服务；
  多实例部署时令牌桶放 Redis（Lua 原子扣减），网关自身保持无状态。
- **领券先动缓存再落库**：库存闸门本地用 `AtomicInteger` CAS、容器内用 Redis + Lua 原子扣减，券 ID 由应用侧生成（异步落库也能立刻返回可用 ID），
  落库失败回补库存；`(user_id, template_id)` 唯一约束兜住并发重复领取，待写券放 Redis 后可跨实例可见。
- **积分靠单号幂等，不靠去重表**：学习/交易用 `LESSON:{id}`、`ORDER:{单号}` 作为 `biz_no`，唯一约束在事务内拦重复，
  重试与重复上报都只加一次分；排行榜按流水聚合，余额与流水永远同源。
- **跨域联动走事件而不是长链路**：支付成功只发一条 `order.paid`，券核销/加课/发积分各自消费、各自重试，
  重试 3 次仍失败进死信队列，交易主链路不会被下游抖动拖慢。
- **管理端两道闸**：`/ar/**` 由 BFF 校验角色后再携带管理员 Token 调下游，下游管理接口各自再跑一次 `AdminGuard`，
  绕过 BFF 也拿不到数据；前端路由守卫只负责体验，不作为安全边界。