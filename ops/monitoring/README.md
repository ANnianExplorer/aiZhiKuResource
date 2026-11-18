# aiZhiKu 可观测性标准栈

对齐《点赞.md》第 9 节「架构优化：系统可观测性优化」：
**Spring Boot Actuator + Micrometer → Prometheus → Grafana + Alertmanager**，
Redis 通过 `redis_exporter` 暴露指标。

> 管理端 `/admin/systemMonitor` 是项目内置的轻量补充面板（单实例、无需部署），
> 不能替代 Prometheus/Grafana 的多实例聚合与历史存储。

## 目录

```
ops/monitoring/
├── docker-compose.yml            # Prometheus + Alertmanager + Redis Exporter + Grafana
├── prometheus.yml                # 抓取配置（业务 job + redis job）
├── alert-rules.yml               # 点赞链路告警规则
├── alertmanager.yml              # 告警路由（默认不外发）
└── grafana/
    ├── provisioning/
    │   ├── datasources/prometheus.yml
    │   └── dashboards/dashboards.yml
    └── dashboards/like-system.json
```

## 启动

前置：后端已运行（`localhost:9527`）、Redis 已运行（`localhost:6379`，无密码）、
Docker Desktop 已启动。

```bash
docker compose -f ops/monitoring/docker-compose.yml up -d
docker compose -f ops/monitoring/docker-compose.yml ps
```

| 服务 | 地址 | 说明 |
|---|---|---|
| Prometheus | http://localhost:9090 | Targets 页面确认 `aizhiku-backend`、`redis` 为 UP |
| Alertmanager | http://localhost:9093 | 默认不外发，只展示告警 |
| Grafana | http://localhost:3001 | `admin/admin`（本地默认值，生产必改） |
| Redis Exporter | http://localhost:9121/metrics | 供 Prometheus 抓取 |

打开 Grafana → Dashboards → aiZhiKu → **aiZhiKu 点赞链路监控**。

停止（保留数据卷）：

```bash
docker compose -f ops/monitoring/docker-compose.yml down
```

## 与《点赞.md》的差异（有意为之）

| 教程 | 本项目 | 原因 |
|---|---|---|
| Grafana `-p 3000:3000` | `3001:3000` | 3000 被前端 Vite dev server 占用 |
| 后端端口 9199 | 9527 | 本项目端口 |
| `metrics_path: /actuator/prometheus` | `/api/actuator/prometheus` | 项目 `server.servlet.context-path=/api` |
| 手动添加 Grafana 数据源/面板 | provisioning 自动加载 | 可版本化、可复现 |
| TiDB / Pulsar 指标 | MySQL(Hikari) / RocketMQ 应用侧指标 | 技术栈不同；MQ 积压由 `like_mq_lag` 暴露 |
| Grafana Alerting | Prometheus rule_files + Alertmanager | 规则可 `promtool` 校验、可进 Git |
| HTTP 用 `{quantile="0.95"}` 取分位值 | HTTP 开启 `percentiles-histogram` 用 `histogram_quantile`；自建 `like.command.duration` 仍用 `{quantile="0.95"}` | 实测 HTTP 自动指标不输出 `quantile=` 序列（只有 bucket）；自建 Timer 的分位值正常输出 |

## 指标来源

1. **Spring Boot / Micrometer**（`/api/actuator/prometheus`）：
   - HTTP：`http_server_requests_seconds_*`（QPS、P50/P95/P99、失败数）
   - JVM：`jvm_memory_*`、`jvm_gc_pause_*`
   - Hikari：`hikaricp_connections_*`
   - 点赞业务：`like_command_total`、`like_command_duration_seconds`、
     `like_admission_total`、`like_cache_access_total`、`like_count_*`、`like_mq_*`
2. **Redis Exporter**：`redis_keyspace_hits_total` / `redis_keyspace_misses_total`（命中率）、
   `redis_evicted_keys_total`、`redis_connected_clients`、`redis_memory_used_bytes`。
3. **RocketMQ 原生指标**：本栈未部署 rocketmq-exporter；当前用应用侧 `like_mq_lag`
   （消费组 lag 采样）与发送/消费计数。需要 Broker 级指标时再独立接入。

## 校验

```bash
# 规则语法（需要 promtool；可用 Prometheus 镜像执行）
promtool check rules ops/monitoring/alert-rules.yml

# compose 配置
docker compose -f ops/monitoring/docker-compose.yml config -q
```

## 安全与生产注意

- Grafana 默认 `admin/admin` 只用于本地；生产必须通过 secret 注入。
- Alertmanager 默认不外发；接入企业微信/钉钉时改 `alertmanager.yml`，**不要提交真实 webhook key**。
- `/api/actuator/prometheus` 当前匿名可读，生产必须收口到内网或加鉴权/独立管理端口。
- 阈值来自本机压测基线（`docs/likes/evidence/stage-4-loadtest-comparison.md`），
  生产按真实容量重标定。
