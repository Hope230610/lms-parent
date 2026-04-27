# LMS 微服务化改造建议清单（基于代码审计）

范围：`gateway-service`、`auth-service`、`user-service`、`book-service`、`borrow-service`、`lms-common`

目标：修复可被绕过的认证鉴权问题、补齐权限边界与撤销能力、提升可扩展性与可运维性。

---

## P0（立即整改：可被绕过/导致认证失效）

### 1) JWT 会话管理逻辑需完善（已改为白名单模式）

- 现状（已改进）：
  - 已从"登录即拉黑"模式改为"会话白名单"模式：登录时写入 `jwt:session:{jti}`，登出时删除
  - 网关现在会检查 Redis 中的 session key 存在性（JwtAuthenticationFilter.java:L88-111）
- 遗留问题：
  - 目前撤销依赖 session 白名单删除，网关已可感知 auth-service 登出
  - 若需要更强的撤销策略，可增加额外黑名单或统一调用 validateToken 做集中校验
- 参考代码：
  - [AuthServiceImpl.java:L75-L85](file:///c:/workspace/code/lms-vue-user/lms-parent/auth-service/src/main/java/com/lms/auth/service/impl/AuthServiceImpl.java#L75-L85)
  - [AuthServiceImpl.java:L151-L159](file:///c:/workspace/code/lms-vue-user/lms-parent/auth-service/src/main/java/com/lms/auth/service/impl/AuthServiceImpl.java#L151-L159)
  - [JwtAuthenticationFilter.java:L88-L111](file:///c:/workspace/code/lms-vue-user/lms-parent/gateway-service/src/main/java/com/lms/gateway/filter/JwtAuthenticationFilter.java#L88-L111)
- 建议落地：
  - 方案 A：网关增加主动撤销检查（查询黑名单或调用 auth-service）
  - 方案 B：保持当前方案，但确保所有登出请求都经过网关

### 2) 网关需完善 Token 撤销状态检查

- 现状（部分改进）：
  - 网关现在会检查 Redis 中的 session key 存在性（L88-111），登出后 session key 被删除，网关会拒绝请求
  - 当前撤销策略为 session 白名单校验，已能覆盖登出撤销
- 参考代码：
  - [JwtAuthenticationFilter.java:L88-L111](file:///c:/workspace/code/lms-vue-user/lms-parent/gateway-service/src/main/java/com/lms/gateway/filter/JwtAuthenticationFilter.java#L88-L111)
- 建议落地：
  - 增加网关主动撤销检查：Redis reactive 查询黑名单或调用 auth-service 的 `validateToken` 接口
  - 统一 401 错误体，不回传验签细节

### 3) JWT 密钥硬编码，配置项无效

- 现状：JWT 通过 `jwt.secret` 配置注入到 `JwtService` 使用，`JwtUtil` 兜底从系统属性/环境变量读取；密钥可按环境配置，但未提供轮换机制。
- 参考代码：
  - [JwtUtil.java:L16-L31](file:///c:/workspace/code/lms-vue-user/lms-parent/lms-common/src/main/java/com/lms/common/util/JwtUtil.java#L16-L31)
  - [JwtAuthenticationFilter.java:L31-L35](file:///c:/workspace/code/lms-vue-user/lms-parent/gateway-service/src/main/java/com/lms/gateway/filter/JwtAuthenticationFilter.java#L31-L35)
  - [gateway application.yml:L62-L75](file:///c:/workspace/code/lms-vue-user/lms-parent/gateway-service/src/main/resources/application.yml#L62-L75)
- 建议落地：
  - 将 JWT 从静态工具类改为可注入组件：从配置读取 `secret/issuer/audience/expiration`。
  - 支持密钥轮换（kid），至少预留多密钥验签能力。

### 4) 禁止下游服务"信任 Header 即授权"（可伪造提权）

- 现状：
  - book/borrow 管理员操作已使用 `@PreAuthorize` 权限校验。
  - book/borrow 安全配置未对业务路径 `permitAll`，仅放行 swagger/doc，其他路径需要认证。
- 参考代码：
  - [BookController.java:L41-L70](file:///c:/workspace/code/lms-vue-user/lms-parent/book-service/src/main/java/com/lms/book/controller/BookController.java#L41-L70)
  - [BorrowController.java:L33-L65](file:///c:/workspace/code/lms-vue-user/lms-parent/borrow-service/src/main/java/com/lms/borrow/controller/BorrowController.java#L33-L65)
  - [book SecurityConfig.java:L22-L30](file:///c:/workspace/code/lms-vue-user/lms-parent/book-service/src/main/java/com/lms/book/config/SecurityConfig.java#L22-L30)
  - [borrow SecurityConfig.java:L22-L30](file:///c:/workspace/code/lms-vue-user/lms-parent/borrow-service/src/main/java/com/lms/borrow/config/SecurityConfig.java#L22-L30)
- 建议落地（优先方案 A）：
  - 方案 A：限制下游仅接收来自网关的请求（内网隔离/mTLS），网关注入签名头（如 `X-Gateway-Signature`）且下游验签；同时在网关剥离客户端注入的同名头（`X-User-Id/X-User-Role/X-Username`）。
  - 方案 B：下游服务自行验 JWT（共享密钥/公钥），禁止直接信任转发头。

### 5) 异常与错误回包信息泄露（含网关 401 JSON 注入风险）

- 现状：
  - 全局异常对 500/403/404 等返回固定文案，不回传底层异常详情。
  - 网关 401 使用 JSON 序列化返回，未拼接原始异常消息。
- 参考代码：
  - [GlobalExceptionHandler.java:L105-L110](file:///c:/workspace/code/lms-vue-user/lms-parent/lms-common/src/main/java/com/lms/common/exception/GlobalExceptionHandler.java#L105-L110)
  - [JwtAuthenticationFilter.java:L91-L97](file:///c:/workspace/code/lms-vue-user/lms-parent/gateway-service/src/main/java/com/lms/gateway/filter/JwtAuthenticationFilter.java#L91-L97)
- 建议落地：
  - 对外统一"通用错误码 + 友好提示 + traceId"，细节只进日志。
  - 网关返回体用安全的 JSON 序列化方式生成。

### 6) 敏感配置去明文（数据库口令等）

- 现状：数据库口令通过环境变量注入，配置中未写死口令。
- 示例参考：
  - [auth application.yml:L8-L15](file:///c:/workspace/code/lms-vue-user/lms-parent/auth-service/src/main/resources/application.yml#L8-L15)
- 建议落地：
  - 改为环境变量/密钥管理（K8s Secret/Vault/Nacos 配置加密）。
  - 分离 `application-dev/test/prod.yml` 并限制生产环境日志与调试开关。

### 7) ✅ [已修复] User Controller IDOR 漏洞

- 现状：代码已添加权限校验逻辑，可防止越权访问。
- 参考代码：
  - [UserController.java:L44-L61](file:///c:/workspace/code/lms-vue-user/lms-parent/user-service/src/main/java/com/lms/user/controller/UserController.java#L44-L61)
- 当前实现：
  ```java
  if (!userId.equals(currentUserId) && !isAdmin) {
      throw new AccessDeniedException("Access denied");
  }
  ```
- 建议：可添加 `@PreAuthorize` 注解使实现更规范

---

## P1（高优先级：权限模型、可用性、可扩展）

### 1) ✅ [已确认安全] user-service 管理端接口授权

- 现状：`AdminController` 类已添加 `@PreAuthorize("hasRole('ADMIN')")` 注解（L21），`SecurityConfig` 已启用 `@EnableMethodSecurity`。
- 参考代码：
  - [AdminController.java:L21](file:///c:/workspace/code/lms-vue-user/lms-parent/user-service/src/main/java/com/lms/user/controller/AdminController.java#L21)
  - [SecurityConfig.java](file:///c:/workspace/code/lms-vue-user/lms-parent/user-service/src/main/java/com/lms/user/config/SecurityConfig.java)
- 状态：✅ 安全，建议保持当前配置

### 2) 修复 user-service 放行路径配置错误

- 现状：user-service 未放行 `/user/*/profile`，当前仅放行 swagger/doc。
- 参考代码：
  - [SecurityConfig.java:L25-L29](file:///c:/workspace/code/lms-vue-user/lms-parent/user-service/src/main/java/com/lms/user/config/SecurityConfig.java#L25-L29)
  - [UserController.java:L26-L39](file:///c:/workspace/code/lms-vue-user/lms-parent/user-service/src/main/java/com/lms/user/controller/UserController.java#L26-L39)
- 建议落地：
  - 修正匹配规则并补充回归测试（至少覆盖 profile GET/PUT）。

### 3) 服务发现/路由去 localhost（支持扩缩容与灰度）

- 现状：网关与 Feign 客户端写死 `http://localhost:*`。
- 参考代码：
  - [gateway application.yml:L20-L52](file:///c:/workspace/code/lms-vue-user/lms-parent/gateway-service/src/main/resources/application.yml#L20-L52)
  - [BookFeignClient.java:L12-L18](file:///c:/workspace/code/lms-vue-user/lms-parent/borrow-service/src/main/java/com/lms/borrow/feign/BookFeignClient.java#L12-L18)
  - [UserFeignClient.java:L12-L18](file:///c:/workspace/code/lms-vue-user/lms-parent/borrow-service/src/main/java/com/lms/borrow/feign/UserFeignClient.java#L12-L18)
- 建议落地：
  - 接入注册发现（Nacos/Eureka），网关路由改 `lb://service-name`。
  - Feign 移除 `url`，使用服务名 + 负载均衡。

### 4) 跨服务一致性：借阅/归还与库存联动

- 现状：borrow-service 仅更新本地借阅/罚款，不联动 book-service 库存与可借状态。
- 参考代码：
  - [BorrowServiceImpl.java:L77-L162](file:///c:/workspace/code/lms-vue-user/lms-parent/borrow-service/src/main/java/com/lms/borrow/service/impl/BorrowServiceImpl.java#L77-L162)
- 建议落地（二选一）：
  - 同步：审批/归还调用 book-service "预扣/确认/回滚库存"接口（需要幂等键、状态机与超时补偿）。
  - 异步：Outbox + MQ 事件（BorrowApproved/ReturnConfirmed），book-service 幂等消费并更新库存，失败走重试/死信。

### 5) 网关安全加固（CORS 需收敛 + Header 剥离）

- 现状：
  - CORS 配置使用 `allowedOriginPatterns: "*"`，生产环境风险高
  - 网关会先剥离 `X-User-*` 后再写入可信值
- 参考代码：
  - [gateway application.yml:L11-L19](file:///c:/workspace/code/lms-vue-user/lms-parent/gateway-service/src/main/resources/application.yml#L11-L19)
  - [JwtAuthenticationFilter.java:L78-L86](file:///c:/workspace/code/lms-vue-user/lms-parent/gateway-service/src/main/java/com/lms/gateway/filter/JwtAuthenticationFilter.java#L78-L86)
- 建议落地：
  - CORS 改为按环境白名单，不在生产使用 `*`
  - 网关统一移除客户端注入的 `X-User-*` 头后再写入可信值

### 6) 重复的 JWT 过滤器代码（维护困难）

- 现状：4 个服务（auth/user/book/borrow）各自实现了几乎完全相同的 JwtAuthenticationFilter，约 66 行重复代码。
- 参考代码：
  - [auth-service JwtAuthenticationFilter](file:///c:/workspace/code/lms-vue-user/lms-parent/auth-service/src/main/java/com/lms/auth/security/JwtAuthenticationFilter.java)
  - [user-service JwtAuthenticationFilter](file:///c:/workspace/code/lms-vue-user/lms-parent/user-service/src/main/java/com/lms/user/security/JwtAuthenticationFilter.java)
  - [book-service JwtAuthenticationFilter](file:///c:/workspace/code/lms-vue-user/lms-parent/book-service/src/main/java/com/lms/book/security/JwtAuthenticationFilter.java)
  - [borrow-service JwtAuthenticationFilter](file:///c:/workspace/code/lms-vue-user/lms-parent/borrow-service/src/main/java/com/lms/borrow/security/JwtAuthenticationFilter.java)
- 建议落地：
  - 提取到 lms-common 模块作为共享组件。
  - 或使用 Spring Security OAuth2 Resource Server 方案。

### 7) 借阅限制检查不完整

- 现状：`applyBorrow` 只检查用户借阅数量上限，未检查：
  - 图书可用库存
  - 用户是否有未支付罚款
- 参考代码：
  - [BorrowServiceImpl.java:L49-L61](file:///c:/workspace/code/lms-vue-user/lms-parent/borrow-service/src/main/java/com/lms/borrow/service/impl/BorrowServiceImpl.java#L49-L61)
- 建议落地：
  - 添加图书库存检查（调用 book-service）。
  - 添加用户罚款欠费检查。

---

## P2（中期优化：工程化、运维、体验）

### 1) 统一响应契约与错误码表（含 traceId）

- 现状：网关 401 的 JSON 与各服务 `Result` 不一致；错误码缺少统一语义与可观测字段。
- 参考代码：
  - [Result.java](file:///c:/workspace/code/lms-vue-user/lms-parent/lms-common/src/main/java/com/lms/common/result/Result.java)
  - [JwtAuthenticationFilter.java:L122-L129](file:///c:/workspace/code/lms-vue-user/lms-parent/gateway-service/src/main/java/com/lms/gateway/filter/JwtAuthenticationFilter.java#L122-L129)
- 建议落地：
  - 建立错误码表（业务/系统/鉴权/参数），统一 `code/msg/traceId/path/timestamp`。
  - 网关与各服务按同一结构返回。

### 2) 可观测性与健康检查

- 建议落地：
  - 引入 `spring-boot-starter-actuator` 与指标采集（Micrometer/Prometheus）。
  - 网关生成/透传 `X-Request-Id`，下游写入 MDC 并打印；日志结构化与脱敏。
  - 关键依赖（DB/Redis/MQ）健康检查与告警。
- 参考：
  - [lms-parent pom.xml](file:///c:/workspace/code/lms-vue-user/lms-parent/pom.xml)

### 3) 密码强度验证不足

- 现状：注册时只检查密码长度（>=6），缺少复杂度要求（大小写、数字、特殊字符）。
- 参考代码：
  - [UsersMapper.xml](file:///c:/workspace/code/lms-vue-user/lms-parent/auth-service/src/main/resources/mapper/UsersMapper.xml)
- 建议落地：
  - 添加密码强度正则验证：
  ```java
  @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&])[A-Za-z\\d@$!%*?&]{8,}$")
  private String password;
  ```

### 4) 预约过期未自动清理

- 现状：预约设置过期日期但无定时任务清理过期预约。
- 参考代码：
  - [BorrowServiceImpl.java:L204-L227](file:///c:/workspace/code/lms-vue-user/lms-parent/borrow-service/src/main/java/com/lms/borrow/service/impl/BorrowServiceImpl.java#L204-L227)
- 建议落地：
  - 添加 `@Scheduled` 定时任务清理过期预约。

### 5) 罚款金额精度问题

- 现状：使用 `BigDecimal.valueOf(0.5)` 可能产生精度问题。
- 参考代码：
  - [BorrowServiceImpl.java:L142](file:///c:/workspace/code/lms-vue-user/lms-parent/borrow-service/src/main/java/com/lms/borrow/service/impl/BorrowServiceImpl.java#L142)
- 建议落地：
  - 使用字符串构造器：`new BigDecimal("0.5")`

### 6) N+1 查询风险

- 现状：关联查询未使用 JOIN，可能导致 N+1 查询。
- 参考代码：
  - [BorrowServiceImpl.java:L51, L194](file:///c:/workspace/code/lms-vue-user/lms-parent/borrow-service/src/main/java/com/lms/borrow/service/impl/BorrowServiceImpl.java#L51)
- 建议落地：
  - 使用 MyBatis resultMap 关联查询。

### 7) 未使用缓存

- 现状：图书分类、用户信息等频繁访问的数据未缓存，每次查询都访问数据库。
- 建议落地：
  - 使用 Redis 缓存热点数据：
    - 图书分类列表
    - 用户权限信息
    - 系统配置参数

### 8) 分页实现不完整

- 现状：`AdminController.getAllUsers()` 实际返回全部用户，未实现分页。
- 参考代码：
  - [AdminController.java:L54-L61](file:///c:/workspace/code/lms-vue-user/lms-parent/user-service/src/main/java/com/lms/user/controller/AdminController.java#L54-L61)
- 建议落地：
  - 使用 PageHelper 或 MyBatis PageInfo 实现分页。

### 9) 缺少业务日志记录

- 现状：敏感操作（借阅审批、权限变更、删除等）缺少审计日志。
- 建议落地：
  - 增加业务操作日志，特别是敏感操作的审计记录。

---

## 推荐执行顺序（最小风险切入）

1. 完善网关 Token 撤销检查机制（P0-1/2 完善）
2. JWT 密钥配置化（P0-3）
3. 下游"鉴权边界"落地（P0-4：A/B 二选一并统一推广）
4. 安全配置校正（P1-2 路径配置）
5. 服务发现与路由改造（P1-3）
6. 借阅/库存一致性方案落地（P1-4）
7. CORS 配置收敛 + Header 剥离（P1-5）
8. 提取 JWT 过滤器到公共模块（P1-6）
9. 借阅限制检查完善（P1-7）

---

## 问题状态汇总

| 问题 | 状态 |
|------|------|
| P0-1 JWT 会话管理 | ✅ 已改为白名单并覆盖登出撤销 |
| P0-2 网关撤销检查 | ✅ 已基于 session 白名单校验 |
| P0-3 JWT 密钥硬编码 | ✅ 已配置化，缺少轮换机制 |
| P0-4 下游信任 Header | ✅ 已使用权限注解且业务路径非放行 |
| P0-5 异常信息泄露 | ✅ 已避免回传内部异常 |
| P0-6 敏感配置明文 | ✅ 已使用环境变量注入 |
| P0-7 IDOR 漏洞 | ✅ 已修复 |
| P1-1 Admin 接口授权 | ✅ 已确认安全 |
| P1-2 路径配置错误 | ✅ 未发现放行错误 |
| P1-3 服务发现 localhost | ❌ 未修复 |
| P1-4 跨服务一致性 | ❌ 未修复 |
| P1-5 CORS + Header | ⚠️ CORS 需收敛，Header 已剥离 |
| P1-6 重复 JWT 过滤器 | ❌ 未修复 |
| P1-7 借阅限制检查 | ❌ 未修复 |
