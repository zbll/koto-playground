# koto-playground

Kotlin 学习项目：**自研微型 HTTP 框架 + 留言板应用（含双 token 鉴权）**。HTTP 服务器、路由、拦截器、日志、依赖注入容器均为手写实现（零第三方框架依赖），数据库与缓存使用成熟组件。

## 技术栈

| 类别 | 技术 |
|------|------|
| 语言 / 构建 | Kotlin 2.0.20、JDK 17、Gradle 8.5 |
| 数据库 | MySQL + HikariCP 连接池 + Exposed DSL |
| 缓存 | Redis + Jedis |
| JSON | Jackson |

## 模块结构

```
koto-playground
├── app/                          # 主应用：留言板 + 鉴权业务
│   ├── controller/               # MessageController、AuthController、UserController
│   ├── service/                  # MessageService、UserService、TokenService
│   ├── repository/               # MessageRepository、UserRepository
│   ├── model/                    # Message、User 及请求 DTO
│   ├── security/                 # PasswordHasher（PBKDF2）、JwtCodec（HMAC-SHA256 JWT）
│   ├── monitor/                  # 运行时状态采集：RuntimeMonitor 及内存/线程/GC 实现
│   ├── lifecycle/                # 生命周期管理：Lifecycle 接口 + 日志/数据库/Redis/HTTP 实现
│   └── interceptor/              # AccessLogInterceptor（耗时）、AuthInterceptor（鉴权）
├── http-server/                  # 自研 HTTP 框架（基于 JDK HttpServer）
│   ├── web/WebServer.kt          # 服务器封装：端口、线程池、注册链
│   ├── web/router/Router.kt      # 注解路由注册与分发
│   ├── web/annotation/           # 路由注解、@Controller、@RequestBody/@RequestParam/@RequestField
│   ├── web/interceptor/          # Interceptor 接口 + RequestLogInterceptor
│   ├── web/binder/               # 请求体绑定（JSON/form/multipart），支持嵌套结构与文件上传
│   ├── web/ApiResult.kt          # 统一响应体 {code, message, data}
│   └── web/ErrorHandler.kt       # 错误响应处理器（404/400/413/500 可自定义）
├── logger/                       # 自研日志库：级别过滤、惰性求值、按天滚动文件
├── database/                     # MySQL 连接模块：HikariCP + Exposed，支持多套配置
├── redis/                        # Redis 连接模块：JedisPool，支持多套配置
└── container/                    # 注解扫描 DI 容器：@Component 及派生注解 @Service/@Repository
```

## 快速开始

### 前置要求

- JDK 17
- 本地 MySQL（默认 `127.0.0.1:3306`，库 `koto_playground`，账号 `root`/`123456`）
- 本地 Redis（默认 `127.0.0.1:6379`）

> 服务启动时会自动创建 `messages`、`users` 表（`CREATE TABLE IF NOT EXISTS`），无需手动建表。

### 配置

各模块自带配置文件（`<module>/src/main/resources/`），修改后无需额外导入：

| 配置文件 | 说明 |
|----------|------|
| `http-server.properties` | `server.port` 端口、`server.threads` 工作线程数、`log.max-body-length` 日志截断长度 |
| `logger.properties` | `log.level` 级别、`log.file` 日志文件、`log.name` 日志名 |
| `database.properties` | `db.url` / `db.user` / `db.password`（多套：`DatabaseConfig.load("orders")` 读 `database-orders.properties`） |
| `redis.properties` | `redis.host` / `redis.port` / `redis.database` |
| `application.properties` | `message.max-length` 留言最大长度、`auth.jwt-secret` JWT 密钥、`auth.access-token-ttl` / `auth.refresh-token-ttl` |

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

所有业务端点带 `/api` 前缀，统一返回 `{code, message, data}`（`code=0` 成功，非 0 与 HTTP 状态码对齐）。

| 方法 | 路径 | 鉴权 | 说明 |
|------|------|------|------|
| GET | `/api/` | 无 | 欢迎页 |
| GET | `/api/health` | 无 | 健康检查（返回时间戳与留言数） |
| GET | `/api/messages` | 无 | 留言列表 |
| POST | `/api/messages` | 无 | 创建留言（`message` 字段必填） |
| POST | `/api/auth/register` | 无 | 注册（不自动登录） |
| POST | `/api/auth/login` | 无 | 登录，返回 access + refresh token |
| POST | `/api/auth/refresh` | 无 | 用 refresh token 换取新 token 对 |
| POST | `/api/auth/logout` | Bearer | 注销，吊销 refresh 并拉黑 access |
| GET | `/api/me` | Bearer | 当前用户信息 |
| GET | `/api/monitor` | 无 | 运行时状态（内存/线程/GC） |

创建留言（JSON）：

```bash
curl -X POST http://localhost:8080/api/messages \
  -H "Content-Type: application/json" \
  -d '{"message":"你好"}'
```

注册并登录：

```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"123456"}'

curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"123456"}'
```

## 项目特点

- **零第三方框架依赖**：HTTP 服务器、路由、拦截器、日志、DI 容器全部手写。
- **注解式开发**：路由（`@GetMapping` 等 + 类级 `@RequestMapping` 前缀）、依赖注入（`@Component` 及其派生注解）、入参 DTO 绑定（`@RequestField`）。
- **入参自动绑定**：请求体按 `Content-Type` 解析（JSON/form/multipart），绑定到 DTO，支持 `required` 必填校验与嵌套结构（对象套对象、数组套对象、对象套数组）。
- **统一返回结构**：所有接口返回 `{code, message, data}`，错误响应也由 `ApiResult` 统一生成。
- **可扩展**：拦截器链（before/after）、错误处理器（`ErrorHandler`）均开放自定义。
- **生命周期管理**：`Lifecycle` 接口统一管理应用启动与关闭（日志/数据库/Redis/HTTP 按序启动、逆序停止）。
- **配置自治**：各模块自带配置文件、自读自初始化，`main` 只做业务组装。
- **模块化**：框架层（http-server / logger / container）与基础设施层（database / redis）相互独立，可单独复用。
