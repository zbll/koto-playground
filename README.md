# learn-kotlin

Kotlin 学习项目：**自研微型 HTTP 框架 + 留言板应用**。HTTP 服务器、路由、拦截器、日志、依赖注入容器均为手写实现（零第三方框架依赖），数据库与缓存使用成熟组件。

## 技术栈

| 类别 | 技术 |
|------|------|
| 语言 / 构建 | Kotlin 2.0.20、JDK 17、Gradle 8.5 |
| 数据库 | MySQL + HikariCP 连接池 + Exposed DSL |
| 缓存 | Redis + Jedis |
| JSON | Jackson |

## 模块结构

```
learn-kotlin
├── src/                          # 主应用：留言板业务（三层架构）
│   ├── controller/               # MessageController：注解路由 + DTO 入参绑定
│   ├── service/                  # MessageService：业务校验
│   ├── repository/               # MessageRepository：Exposed DSL 持久化
│   ├── model/                    # Message、CreateMessageRequest
│   └── interceptor/              # AccessLogInterceptor：请求耗时日志
├── src/http-server/              # 自研 HTTP 框架（基于 JDK HttpServer）
│   ├── web/WebServer.kt          # 服务器封装：端口、线程池、注册链
│   ├── web/router/Router.kt      # 注解路由注册与分发
│   ├── web/annotation/           # @GetMapping/@PostMapping/@PutMapping/@DeleteMapping/@PatchMapping/@RequestMapping/@RequestField
│   ├── web/interceptor/          # Interceptor 接口 + RequestLogInterceptor
│   ├── web/binder/RequestBinder.kt  # 请求体（JSON/form）自动绑定 DTO，支持嵌套结构
│   └── web/ErrorHandler.kt       # 错误响应处理器（404/400/500 可自定义）
├── src/logger/                   # 自研日志库：级别过滤、惰性求值、按天滚动文件
├── src/database/                 # MySQL 连接模块：HikariCP + Exposed，支持多套配置
├── src/redis/                    # Redis 连接模块：JedisPool，支持多套配置
└── src/container/                # 注解扫描 DI 容器：@Component/@Repository/@Service/@Controller
```

## 快速开始

### 前置要求

- JDK 17
- 本地 MySQL（默认 `127.0.0.1:3306`，库 `learn_kotlin`，账号 `root`/`123456`）
- 本地 Redis（默认 `127.0.0.1:6379`）

> 服务启动时会自动创建 `messages` 表（`CREATE TABLE IF NOT EXISTS`），无需手动建表。

### 配置

各模块自带配置文件（`src/<module>/src/main/resources/`），修改后无需额外导入：

| 配置文件 | 说明 |
|----------|------|
| `http-server.properties` | `server.port` 端口、`server.threads` 工作线程数、`log.max-body-length` 日志截断长度 |
| `logger.properties` | `log.level` 级别、`log.file` 日志文件、`log.name` 日志名 |
| `database.properties` | `db.url` / `db.user` / `db.password`（多套：`DatabaseConfig.load("orders")` 读 `database-orders.properties`） |
| `redis.properties` | `redis.host` / `redis.port` / `redis.database` |
| `application.properties` | `message.max-length` 留言最大长度 |

### 启动

```bash
./gradlew run
```

启动后访问 http://localhost:8080。

### 测试

```bash
./gradlew test
```

> 数据库/Redis 集成测试需本地 MySQL 与 Redis 处于运行状态。

## API

所有端点带 `/api` 前缀（类级 `@RequestMapping("/api")`）。

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/` | 欢迎页 |
| GET | `/api/health` | 健康检查（返回时间戳与留言数） |
| GET | `/api/messages` | 留言列表 |
| POST | `/api/messages` | 创建留言（`message` 字段必填） |

POST 示例（JSON）：

```bash
curl -X POST http://localhost:8080/api/messages \
  -H "Content-Type: application/json" \
  -d '{"message":"你好"}'
```

也支持 `application/x-www-form-urlencoded`：

```bash
curl -X POST http://localhost:8080/api/messages \
  -d 'message=你好'
```

## 项目特点

- **零第三方框架依赖**：HTTP 服务器、路由、拦截器、日志、DI 容器全部手写。
- **注解式开发**：路由（`@GetMapping` 等 + 类级 `@RequestMapping` 前缀）、依赖注入（`@Service`/`@Repository`/`@Controller`）、入参 DTO 绑定（`@RequestField`）。
- **入参自动绑定**：请求体按 `Content-Type` 解析（JSON/form），绑定到 DTO，支持 `required` 必填校验与嵌套结构（对象套对象、数组套对象、对象套数组）。
- **可扩展**：拦截器链（before/after）、错误处理器（`ErrorHandler`）均开放自定义。
- **配置自治**：各模块自带配置文件、自读自初始化，`main` 只做业务组装。
- **模块化**：http-server / logger / database / redis / container 相互独立，可单独复用。
