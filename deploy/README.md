# 部署与运维（容器）

本目录与根目录 `docker-compose.yml` 一起构成生产（单机）部署方案：一条命令拉起
**MySQL 8 + Redis 7 + RabbitMQ 3.13 + Nacos 2.4**、9 个 Java 服务、AI 中台、RAG 检索服务和 Nginx 前端。

## 架构

```
浏览器
  └─ web（Nginx :80，托管 Vue 静态资源，/api/* 反代到网关，SSE 不缓冲）
       └─ zx-gateway :8080（限流：Redis 令牌桶；路由：lb://服务名，由 Nacos 提供实例）
            ├─ zx-user        :8081   认证与用户
            ├─ zx-course      :8082   课程
            ├─ zx-aigc        :8083   AI 接入层（SSE 透传）
            ├─ zx-learning    :8084   课表 / 播放进度（Redis 缓存 + 延迟落库）
            ├─ zx-trade       :8085   预下单 / 支付 / 订单（发 order.paid 事件）
            ├─ zx-coupon      :8086   优惠券（Redis Lua 扣库存、异步落库、消费 order.paid）
            ├─ zx-interaction :8087   点赞 / 积分 / 排行榜（Redis 计数 + ZSet，消费事件）
            └─ zx-admin       :8088   管理端 BFF

依赖：mysql:8.4 · redis:7.4 · rabbitmq:3.13-management · nacos/nacos-server:v2.4.3
AI：agent-center :8090（FastAPI + LangGraph）→ rag :8091（SQLite FTS5 检索）
事件：zx.learning.topic（lesson.finished）、zx.order.topic（order.paid），统一死信 zx.dlx.topic
```

## 前置要求

- Docker Engine / Docker Desktop（支持 `docker compose` v2，BuildKit 已开启）
- 建议内存 **8G 以上**（MySQL 512M + Nacos 512M + RabbitMQ 256M + 12 个应用进程）
- 磁盘 10G 以上（镜像与数据卷）

## 首次启动

```bash
cp .env.example .env
# 必须修改：ZX_JWT_SECRET、AGENT_JWT_SECRET、MYSQL_ROOT_PASSWORD、REDIS_PASSWORD、RABBITMQ_PASSWORD

docker compose up -d --build      # 首次构建 10 个 Java 镜像 + Python + 前端
docker compose ps                 # 等待全部 healthy（首次 Java 构建与启动约需数分钟）
```

打开 `http://localhost`。

| 账号 | 密码 | 角色 |
|---|---|---|
| 13800000001 | 123456 | 学员 |
| 13900000001 | 123456 | 讲师（可进管理端 `/admin`） |

> 数据由各服务的 Seeder 在首次启动时写入（课程、课表、券模板、演示账号）。

## 端口

| 组件 | 容器内 | 宿主（可在 .env 改） |
|---|---|---|
| web（Nginx） | 80 | `${WEB_PORT:-80}` |
| zx-gateway | 8080 | `${GATEWAY_PORT:-8080}` |
| zx-user / course / aigc / learning / trade / coupon / interaction / admin | 8081–8088 | 同名变量 |
| agent-center / rag | 8090 / 8091 | `${AGENT_CENTER_PORT}` / `${RAG_PORT}` |
| mysql / redis / nacos / rabbitmq | 3306 / 6379 / 8848(9848) / 5672、15672 | 同名变量 |

Nacos 控制台：`http://localhost:8848/nacos`（默认无鉴权，仅限内网/本机，生产请开启 `NACOS_AUTH_ENABLE`）。
RabbitMQ 管理台：`http://localhost:15672`（`.env` 里的 `RABBITMQ_USER` / `RABBITMQ_PASSWORD`）。

## 配置说明

- **profile**：所有 Java 服务在容器内使用 `SPRING_PROFILES_ACTIVE=docker`
  （`application-docker.yml`：MySQL 数据源、Redis、RabbitMQ、Nacos、Prometheus、健康检查）。
  不带该 profile 时仍是 H2 + 进程内缓存，本地 `mvn` 直接跑，不需要任何中间件。
- **Nacos 配置中心**：可选。服务启动时以 `optional:nacos:<服务名>.yml` 方式拉取配置，
  在 Nacos 里新建同名 Data ID（YAML）即可覆盖；没建也不会启动失败。
- **环境变量**：`docker-compose.yml` 的 `x-java-env` 是公共变量，单服务差异项在各自 `environment` 里。
- **事件开关**：`ZX_MQ_ENABLED=true` 时 cross-domain 走 RabbitMQ；设为 `false` 回退同步 HTTP。
- **模型**：默认 `LLM_PROVIDER=mock`（无需 Key 即可对话）；接真实模型改为 `openai` 并填 `LLM_API_KEY`。

## 常用运维

```bash
docker compose logs -f zx-gateway            # 跟踪某个服务日志
docker compose restart zx-trade              # 重启单个服务
docker compose up -d --build zx-coupon       # 改了代码后只重建一个服务
docker compose stop                          # 停止（保留数据）
docker compose down                          # 删除容器与网络（保留数据卷）
docker compose down -v                       # 连数据卷一起删除（清库重来）

docker compose exec mysql mysql -uroot -p     # 进 MySQL
docker compose exec redis redis-cli -a "$REDIS_PASSWORD"
docker compose exec rabbitmq rabbitmqctl list_queues name messages
curl -s localhost:8080/actuator/health        # 健康检查
curl -s localhost:8080/actuator/prometheus | head   # 指标
```

健康检查：每个 Java 服务 90s 内启动（`start_period`），失败会重试 12 次；网关要等 8 个业务服务 healthy 后才启动，前端只等网关启动。

## 数据备份

```bash
docker compose exec mysql sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --databases zx_user zx_course zx_learning zx_trade zx_coupon zx_interaction' > backup-$(date +%F).sql
```

Redis（AOF）与 AI 中台的 SQLite 都在命名卷里（`redis-data`、`agent-data`、`rag-data`），
需要迁移时用 `docker run --rm -v zhixing-v2_agent-data:/data -v $PWD:/backup alpine tar czf /backup/agent-data.tgz /data`。

## 常见问题

| 现象 | 处理 |
|---|---|
| 服务反复重启，日志报 Nacos/MySQL 连接失败 | 中间件还没就绪。等 `docker compose ps` 中 mysql/nacos 为 healthy 后 `docker compose restart <服务>` |
| 首次启动 MySQL 初始化较慢 | 初始化脚本只在数据卷为空时执行；日志 `Creating databases` 完成后才会 healthy |
| 端口被占用（Windows 常见 80/3306） | 在 `.env` 改 `WEB_PORT` / `MYSQL_PORT` 等宿主端口，容器内端口不要改 |
| 页面能打开但接口 502 | 看 `docker compose logs zx-gateway`，通常是某个下游服务未 healthy；网关会等它们 |
| 改了 Java 代码没生效 | `docker compose up -d --build <服务名>`，镜像不会自动更新 |
| 券/积分事件没反应 | 检查 `docker compose exec rabbitmq rabbitmqctl list_queues`；失败消息在 `*.dlq` 队列 |
| 想清空演示数据重来 | `docker compose down -v` 后重新 `up -d --build` |
| Nacos 里看不到服务 | 确认服务日志有 `nacos registry` 且 `NACOS_SERVER_ADDR=nacos:8848`；容器内不需要写宿主 IP |