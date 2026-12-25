<div align="center">

# LabDesk

**实验室设备并发预约、故障工单与只读预约 Agent 平台**

*Concurrent Resource Booking · Optimistic State Machine · Redis Lua Cache Consistency · Identity-Bound Agent*

<br/>

![Vue 3](https://img.shields.io/badge/Vue-3.5-4FC08D?style=flat-square&logo=vuedotjs&logoColor=white)
![Vite](https://img.shields.io/badge/Vite-6-646CFF?style=flat-square&logo=vite&logoColor=white)
![Java 17](https://img.shields.io/badge/Java-17-007396?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.15-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![MyBatis](https://img.shields.io/badge/MyBatis-3.0.5-CC2927?style=flat-square)
![MySQL](https://img.shields.io/badge/MySQL-8.4-4479A1?style=flat-square&logo=mysql&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-7.4-DC382D?style=flat-square&logo=redis&logoColor=white)
![Spring AI Alibaba](https://img.shields.io/badge/Spring%20AI%20Alibaba-1.1.2-FF6A00?style=flat-square)
![DashScope](https://img.shields.io/badge/DashScope-Read--Only%20Agent-6F42C1?style=flat-square)

<br/>

[源码导览](#核心源码导览) · [核心亮点](#核心工程亮点) · [架构与流程](#系统架构与核心流程) · [界面预览](#界面预览) · [验证结果](#并发与功能验证) · [API 概览](#核心-api-概览) · [快速启动](#本地快速启动与测试)

<br/>

**20 线程并发争抢 1 成功 / 19 冲突** &nbsp;|&nbsp; **5 状态同事务审计流水** &nbsp;|&nbsp; **Redis Lua 代际防旧读覆盖** &nbsp;|&nbsp; **4 轮模型 / 8 次工具受控只读 Agent**

</div>

---

> [!IMPORTANT]
> ### 核心源码导览
>
> | 核心模块 | 工程实现要点 | 核心源码入口 |
> | :--- | :--- | :--- |
> | **并发预约与幂等防重** | 设备行锁 `FOR UPDATE`、半开区间 `[start, end)` 重叠检查、`(user_id, request_key)` 联合唯一键幂等 | [`BookingServiceImpl.java`](src/main/java/dev/labdesk/service/impl/BookingServiceImpl.java)<br/>[`BookingMapper.xml`](src/main/resources/mapper/BookingMapper.xml) |
> | **工单状态机与审计留痕** | 静态状态转移表、角色与归属校验、`version + status` 乐观锁、状态变更与 `ticket_event` 同事务 | [`TicketServiceImpl.java`](src/main/java/dev/labdesk/service/impl/TicketServiceImpl.java)<br/>[`schema.sql`](src/main/resources/schema.sql) |
> | **Redis Lua 代际缓存一致性** | 事务提交后 Lua 原子轮换 `generation` 并删列表缓存；查询回填校验代际防旧读覆盖，故障自动降级 MySQL | [`DeviceCacheMapper.java`](src/main/java/dev/labdesk/mapper/DeviceCacheMapper.java)<br/>[`DeviceCacheInvalidation.java`](src/main/java/dev/labdesk/service/impl/DeviceCacheInvalidation.java)<br/>[`DeviceServiceImpl.java`](src/main/java/dev/labdesk/service/impl/DeviceServiceImpl.java) |
> | **身份绑定只读预约 Agent** | Spring AI Alibaba 接入 DashScope、关闭框架自动循环、手动限 4 轮/8 工具、每请求绑定登录身份与 3 个只读工具 | [`AgentServiceImpl.java`](src/main/java/dev/labdesk/service/impl/AgentServiceImpl.java)<br/>[`DashScopeAgentModelClient.java`](src/main/java/dev/labdesk/integration/DashScopeAgentModelClient.java)<br/>[`ReservationTools.java`](src/main/java/dev/labdesk/service/impl/ReservationTools.java) |

---

## 核心工程亮点

### 1. 并发设备预约与幂等防重（MySQL 行锁 + 半开区间 + 联合唯一键）
- 预约事务内先通过 `SELECT ... FROM device WHERE id = ? FOR UPDATE` 对设备主键加悲观行锁，串行化同一设备的并发预订请求。
- 按半开区间 `[start, end)`（`start_at < end AND end_at > start`）判定时间重叠，允许首尾相邻预约无缝衔接，杜绝“超卖/撞期”。
- 使用 `uk_booking_request(user_id, request_key)` 联合唯一约束配合请求体参数校验（`deviceId`、`start`、`end`），实现同键同参幂等重放、同键异参拒绝；取消预约采用 `version` 乐观锁防并发冲突。

### 2. 故障工单状态机与同事务审计留痕
- 通过静态状态转移表严格约束 `OPEN → ACCEPTED → PROCESSING → RESOLVED → CLOSED`，结合角色（管理员/报修人）与工单归属权限校验。
- 状态流转使用 `WHERE id = ? AND version = ? AND status = ?` 乐观锁原子更新，防止并发覆盖；每次状态变更与 `ticket_event` 审计记录写入**同一数据库事务**，保障状态与流水强一致。

### 3. Redis Lua 代际校验缓存一致性
- 为避免传统 Cache Aside“先删后写 / 并发旧读回写”导致的脏缓存，设备列表缓存引入无 TTL 随机 UUID 代际键 `labdesk:cache:{devices}:generation` 与列表数据键 `labdesk:cache:{devices}:list`（TTL `300s + 0–20%` 随机抖动防雪崩）。
- 设备新增、改名或启停事务提交后，在 `TransactionSynchronization.afterCommit` 执行 Lua 脚本原子轮换代际并删除列表缓存；查询回填前由 Lua 比对代际是否一致，彻底阻止并发旧读覆盖新状态；Redis 不可用时自动降级回查 MySQL。

### 4. 身份绑定只读预约 Agent 与知识问答
- 通过 Spring AI Alibaba 接入 DashScope，显式关闭框架自动工具循环（`internalToolExecutionEnabled(false)`），由服务端手动接管有界执行循环，硬上限 **4 轮模型调用 / 8 次工具调用**。
- 每次对话请求基于已认证的登录态构造独立 `new ReservationTools(actor)`，杜绝模型通过参数伪造他人身份；开放 3 个只读工具：`search_devices`、`query_availability`（`O(n)` 区间裁剪/合并/求补计算空闲窗口）、`list_my_bookings`（101 行截断检测）。
- 另提供独立的关键词知识问答模块（支持可选 DeepSeek 总结与无证据/降级模式），认证采用 BCrypt + Redis 不透明令牌会话（固定 2h TTL）。

---

## 系统架构与核心流程

### 1. 整体分层架构

```mermaid
flowchart LR
    UI[Web 工作台] --> INT[AuthInterceptor<br/>Redis 不透明会话令牌]
    INT --> CTL[Controller 层<br/>Device · Booking · Ticket · Knowledge · Agent]
    CTL --> SVC[Service 层<br/>行锁事务 · 状态机 · 手动工具循环]
    SVC --> DB[(MyBatis · MySQL 8.4)]
    SVC --> RD[(Redis 7.4<br/>会话 & Lua 代际缓存)]
    SVC --> LLM[Spring AI Alibaba<br/>DashScope 只读工具 Agent]
    SVC --> QA[关键词知识库<br/>可选 DeepSeek 摘要]
```

### 2. 故障工单状态机

```mermaid
stateDiagram-v2
    [*] --> OPEN: 用户创建报修
    OPEN --> ACCEPTED: 管理员受理
    ACCEPTED --> PROCESSING: 管理员开始处理
    PROCESSING --> RESOLVED: 管理员标记解决
    RESOLVED --> CLOSED: 创建人或管理员关闭
    CLOSED --> [*]
```

### 3. Redis Lua 代际缓存一致性时序

```mermaid
sequenceDiagram
    participant W as 写请求（管理员启停设备）
    participant R as 并发读请求
    participant DB as MySQL
    participant Redis as Redis（Lua 原子脚本）

    R->>Redis: 读取 generation=G1，列表未命中
    R->>DB: 查询设备列表（读到旧快照 S1）
    W->>DB: 加设备行锁并提交状态更新（S2）
    DB-->>W: 事务提交成功（afterCommit）
    W->>Redis: Lua: 轮换 generation=G2 并删除 list
    R->>Redis: Lua 回填（携带 G1 与 S1）
    Redis-->>R: 校验 G1 ≠ G2，拒绝写入旧数据
```

---

## 界面预览

> 基于 **Vue 3 + Vite** 构建的多视图运营台（全新隔离 MySQL/Redis 实跑截图，演示设备与预约数据）。

<table>
  <tr>
    <th align="center" width="50%">设备预约看板（08:00–22:00 实时占用条与幂等预约台）</th>
    <th align="center" width="50%">故障工单台（主从双栏、五阶段状态机与审计时间线）</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/labdesk-bookings.png" alt="LabDesk 设备预约看板" width="100%"/></td>
    <td align="center"><img src="docs/images/labdesk-tickets.png" alt="LabDesk 故障工单台" width="100%"/></td>
  </tr>
  <tr>
    <th align="center" width="50%">AI 预约助手（只读工具调用卡片与右侧护栏面板）</th>
    <th align="center" width="50%">设备与缓存管理（Redis Lua 代际横幅与硬件卡片网格）</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/labdesk-agent.png" alt="LabDesk AI 预约助手" width="100%"/></td>
    <td align="center"><img src="docs/images/labdesk-devices.png" alt="LabDesk 设备与缓存管理" width="100%"/></td>
  </tr>
</table>

---

## 并发与功能验证

以下验证均在真实 MySQL 8.4 + Redis 7.4 环境下执行完成：

| 验证项 | 验证入口 / 场景 | 结果 |
| :--- | :--- | :--- |
| 设备并发预约争抢 | 20 个并发线程争抢同一设备重叠时段（[`tests/smoke.py`](tests/smoke.py)） | 严格 **1 次成功 / 19 次冲突**，无超卖或脏区间 |
| 工单并发状态流转 | 20 个并发线程争抢同一工单版本流转（[`tests/smoke.py`](tests/smoke.py)） | 严格 **1 次成功 / 19 次冲突**，完整生命周期记录 **5 条**审计事件 |
| 缓存代际与并发防覆盖 | [`DeviceCacheRedisIntegrationTest.java`](src/test/java/dev/labdesk/mapper/DeviceCacheRedisIntegrationTest.java)（`-Dlab.redis.integration=true`） | 通过真实 Redis Lua 原子轮换与旧读回填拦截测试 |
| 只读预约 Agent 循环与边界 | [`AgentServiceImplTest.java`](src/test/java/dev/labdesk/service/impl/AgentServiceImplTest.java) · [`tests/agent_smoke.py`](tests/agent_smoke.py) | 通过工具上限、身份绑定、协议替身与异常降级验证 |
| 区间求补算法与架构检查 | [`ReservationQueryServiceImplTest.java`](src/test/java/dev/labdesk/service/impl/ReservationQueryServiceImplTest.java) · [`tests/architecture.py`](tests/architecture.py) | 全部通过 |

> [!NOTE]
> **边界说明**：当前 `agent_smoke.py` 采用本地原生 DashScope 协议替身 + 真实数据库工具进行回归验收，未包含付费模型质量打分；预约与工单列表采用 100 条上限截断保护（101 行检测）而非游标分页，亦未伪造高 QPS 压测指标。

---

## 核心 API 概览

<details open>
<summary><b>展开 / 收起核心 REST API 清单</b></summary>
<br/>

| 模块 | 方法与路径 | 说明 |
| :--- | :--- | :--- |
| 认证 | `POST /api/login` · `POST /api/logout` | BCrypt 校验，签发/注销 Redis 会话令牌 |
| 设备 | `GET /api/devices` | 读取设备列表（Redis Lua 代际缓存 + MySQL 降级） |
| 设备（管理员） | `POST /api/devices` · `POST /api/devices/{id}/update` · `POST /api/devices/{id}/status` | 新增/改名/启停，事务提交后原子失效缓存 |
| 预约 | `GET /api/bookings` · `POST /api/bookings` · `POST /api/bookings/{id}/cancel` | 行锁防重叠、请求头 `Idempotency-Key` 幂等、版本乐观锁取消 |
| 工单 | `GET /api/tickets` · `POST /api/tickets` · `POST /api/tickets/{id}/transition` · `GET /api/tickets/{id}/events` | 状态机流转、版本控制与同事务事件流水 |
| 知识问答 | `POST /api/knowledge/ask` | 关键词匹配规则库（可选外部模型总结） |
| 智能助手 | `GET /api/agent/status` · `POST /api/agent/chat` | 只读预约 Agent（最多 4 轮模型 / 8 次工具调用） |

</details>

---

## 项目目录结构

```text
labdesk/
├── frontend/                          # Vue 3 + Vite 多视图 SPA（构建输出至 src/main/resources/static/）
│   └── src/components/                # LoginView · BookingBoardView · TicketSplitView · AgentCopilotView · DeviceAdminView
├── pom.xml
├── build.ps1                          # Maven 构建与测试脚本
├── start.ps1 / stop.ps1               # Windows 本地启动/停止脚本（支持环境变量）
├── src/main/
│   ├── java/dev/labdesk/
│   │   ├── common/                    # 统一异常与错误响应
│   │   ├── config/                    # Web 拦截器与演示数据初始化
│   │   ├── controller/                # REST API 入口
│   │   ├── dto/ · entity/ · vo/       # 请求、实体与响应模型
│   │   ├── integration/               # DashScope Agent 与 DeepSeek 问答客户端
│   │   ├── mapper/                    # MyBatis Mapper 与 Redis Lua 缓存映射
│   │   ├── security/                  # BearerToken 解析与 AuthInterceptor
│   │   └── service/impl/              # 核心业务事务、状态机与只读工具实现
│   └── resources/
│       ├── application.yaml           # 环境变量配置
│       ├── schema.sql                 # MySQL 表结构与约束索引
│       ├── mapper/                    # MyBatis SQL XML
│       └── static/index.html          # 单页 Web 工作台
├── src/test/java/dev/labdesk/         # Java 单元测试与真实 Redis 集成测试
├── tests/                             # HTTP 并发冒烟、Agent 协议替身与架构校验脚本
└── docs/images/                       # 界面预览截图
```

---

## 本地快速启动与测试

环境要求：JDK 17+、Maven 3.9+、MySQL 8.4+、Redis 7.4+。

```powershell
# 编译与单元测试（不依赖外部 Redis）
mvn -B -ntp verify

# 开启真实 Redis 集成测试
mvn -B -ntp test -Dlab.redis.integration=true
```

<details>
<summary><b>展开查看环境变量启动与端到端验证命令</b></summary>
<br/>

```powershell
$env:LAB_DB_URL       = 'jdbc:mysql://127.0.0.1:3307/labdesk?connectionTimeZone=Asia/Shanghai'
$env:LAB_DB_USER      = 'labdesk'
$env:LAB_DB_PASSWORD  = '<your-mysql-password>'
$env:LAB_REDIS_HOST   = '127.0.0.1'
$env:LAB_REDIS_PORT   = '6379'

# 可选：启用只读预约 Agent（不配置时自动提示未配置，核心业务照常运行）
$env:DASHSCOPE_API_KEY = '<your-dashscope-key>'

java -jar target/labdesk.jar
```

启动后访问 `http://127.0.0.1:18080/`。当 `LAB_DEMO_ENABLED=true`（默认）时，初始化演示账号：管理员 `admin`、普通成员 `alice` / `bob`，默认密码为 `labdesk-demo`（可通过 `LAB_DEMO_PASSWORD` 覆盖）。

> Windows 下也可配置 `LAB_MYSQL_HOME` 与 `LAB_REDIS_HOME` 后直接运行 `.\start.ps1` 自动拉起本地依赖与服务，使用 `.\stop.ps1` 停止。

#### 端到端验证脚本

```powershell
python tests/smoke.py
python tests/agent_smoke.py
python tests/architecture.py
```

</details>
