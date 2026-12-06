# Spring Boot Security

## Overview

Spring Boot 3.2.0 service with session-based login and a protected `Hello World` endpoint.

Spring MVC provides the routes. Spring Security manages authentication,
sessions, and CSRF checks. The demo account is stored in memory.

## Installation

Install JDK 17 and Maven 3.6.3 or later, then open the folder containing `pom.xml`. Maven downloads the dependencies on the first build or run.

## Usage

Start the service from the project folder.

```powershell
mvn spring-boot:run
```

`GET /api/hello` returns plain-text `Hello World` for an authenticated session or `401` otherwise. Login accepts URL-encoded fields. Login and logout require the CSRF token header and session cookie from `GET /api/csrf`. Missing or invalid tokens return `403`.

With the server running at `127.0.0.1:8080`, open a second PowerShell terminal and run this example with the built-in test account. It fetches a fresh CSRF token after login.

```powershell
& {
    $ErrorActionPreference = 'Stop'
    $base = 'http://127.0.0.1:8080'
    $csrf = Invoke-RestMethod "$base/api/csrf" -SessionVariable session
    $headers = @{ $csrf.headerName = $csrf.token }
    Invoke-RestMethod "$base/api/login" -Method Post -WebSession $session -Headers $headers `
        -ContentType 'application/x-www-form-urlencoded' -Body @{ username = 'test'; password = '123456' }

    $hello = Invoke-RestMethod "$base/api/hello" -WebSession $session
    if ($hello -cne 'Hello World') { throw 'Expected Hello World.' }
    $hello

    $csrf = Invoke-RestMethod "$base/api/csrf" -WebSession $session
    Invoke-RestMethod "$base/api/logout" -Method Post -WebSession $session -Headers @{ $csrf.headerName = $csrf.token }
    try { Invoke-RestMethod "$base/api/hello" -WebSession $session | Out-Null }
    catch {
        if ([int]$_.Exception.Response.StatusCode -ne 401) { throw }
        'Logout verified with HTTP 401'
        return
    }
    throw 'Expected HTTP 401 after logout.'
}
```

## Endpoints

| Method | Path | Authentication | Purpose |
| --- | --- | --- | --- |
| `GET` | `/api/csrf` | No login required | Returns a CSRF header name and token |
| `POST` | `/api/login` | Credentials required | Authenticates and creates a session |
| `GET` | `/api/hello` | Authenticated session | Returns plain text `Hello World` |
| `POST` | `/api/logout` | Authenticated session | Ends the current session |

Spring Security provides login and logout. They accept URL encoded fields.
The CSRF endpoint returns a header name and token. Send the token in that
header and preserve the session cookie.

## Authentication flow

1. Request /api/csrf and retain the token and session cookie.
2. Send URL encoded credentials to /api/login with the token header and cookie.
3. Call /api/hello with the authenticated session cookie.
4. Fetch a fresh token in that session before calling /api/logout.
5. Confirm /api/hello returns 401 after logout.

The PowerShell example above runs these steps and checks the response. A browser
client should handle credentials and the session cookie through a same-origin
request flow.

## Security behavior

| Request condition | Expected status |
| --- | ---: |
| `GET /api/hello` without a logged-in session | `401` |
| Login with a correct username, password, and CSRF token | Login succeeds |
| Login without a valid CSRF token | `403` |
| Login with an incorrect password and valid CSRF token | `401` |
| `GET /api/hello` after successful login | `200` |
| `GET /api/hello` after logout | `401` |
| Logout without a valid CSRF token | `403` |

The demo user is `test` with password `123456`. The password is encoded with
BCrypt before it is placed in the in-memory user service. This sample account
is intended for local evaluation and should not be used as a production
credential.

## Project structure

Main.java starts the app. SecurityConfig.java defines the security filter chain
and in-memory account. Controllers provide the CSRF and Hello endpoints.
SecurityIntegrationTest.java checks the HTTP login and logout behavior.

## Build and test

Build the project and run the integration test from the directory that contains
`pom.xml`.

```powershell
mvn test
mvn package
```

The integration test starts the application on a random port and checks
unauthenticated access, CSRF rejection, invalid credentials, and login/logout.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| Maven cannot resolve dependencies | Check network access and that Maven can reach its configured repository |
| The service cannot bind to port 8080 | Stop the process using the port or configure a different server port |
| Login returns `403` | Fetch `/api/csrf` and send its token under the returned header name |
| Login returns `401` | Check the URL encoded `username` and `password` fields |
| Hello returns `401` after login | Preserve the session cookie returned by the login flow |
| Logout returns `403` | Fetch a fresh token using the authenticated session before logout |
| Hello still appears authenticated | Confirm logout completed and the follow-up request uses the same client session |

CSRF protection is enabled for state changing requests. Preserve both the
cookie and token to reproduce the browser-style flow.


## API 契约详解

### 获取 CSRF token

请求使用 GET /api/csrf。

该路径不要求已经登录。

响应为 JSON。

```json
{
  "headerName": "header name returned by the server",
  "token": "token returned by the server"
}
```

headerName 和 token 都由服务端返回。

客户端必须使用响应中的 headerName 作为后续请求的请求头名称。

不要假设所有环境、Spring Security 配置或版本都使用同一个 header 名称。

CSRF token 与浏览器会话相关联。

保留发出请求时得到的会话 Cookie。

在登录 POST 请求中同时发送 Cookie 和 token 请求头。

在退出 POST 请求中再次获取当前会话中的 token。

### 登录

登录地址是 POST /api/login。

请求体格式是 application/x-www-form-urlencoded。

字段名称为 username 和 password。

默认本地账户用户名是 test。

默认本地账户密码是 123456。

登录端点允许匿名请求，但仍然需要有效的 CSRF token。

成功时返回 HTTP 200 和 JSON 消息。

```json
{
  "code": 200,
  "message": "Login successful"
}
```

用户名或密码错误时返回 HTTP 401。

```json
{
  "code": 401,
  "message": "Invalid username or password"
}
```

成功登录后，继续使用响应关联的 JSESSIONID Cookie。

不要在下一次请求中创建一个全新的 HTTP 客户端。

新客户端没有已登录会话。

### 获取受保护内容

受保护的路径为 GET /api/hello。

请求必须携带成功登录后获得的会话 Cookie。

成功响应的正文是纯文本 Hello World。

成功响应的媒体类型为 text/plain。

未登录时返回 HTTP 401 和 JSON 错误消息。

```json
{
  "code": 401,
  "message": "Authentication required"
}
```

### 退出登录

退出地址为 POST /api/logout。

退出请求需要当前会话 Cookie 和 CSRF token 请求头。

成功时返回 HTTP 200。

服务端使当前 HTTP session 无效。

服务端清除认证状态并删除 JSESSIONID Cookie。

退出后再次访问 /api/hello 应返回 HTTP 401。

GET /api/logout 不是退出操作。

配置只启用 Spring Security 的 POST 退出路径。

## 一次完整的会话流程

1. GET /api/csrf，保存 Cookie 和返回的 headerName、token。
2. POST /api/login，发送 URL encoded 用户名和密码。
3. 登录请求使用第一步返回的 Cookie 和 CSRF 请求头。
4. 登录成功后保留服务端返回或更新的 Cookie。
5. 用同一客户端 GET /api/hello 并检查正文。
6. 再次 GET /api/csrf，获取当前会话的新 token。
7. 使用该 token 和 Cookie POST /api/logout。
8. 再用原客户端 GET /api/hello，预期得到 401。

不要为每个请求重新创建无 Cookie 的 HTTP 客户端。
不要用其他浏览器会话中的 token。
退出前的 GET 请求不会代替 POST 退出。
检查状态码和响应 JSON，而不是只看终端提示。

## HTTP 状态码参考

| 场景 | 状态码 | 说明 |
| --- | ---: | --- |
| 获取 CSRF token | 200 | 返回 headerName 和 token |
| 登录成功 | 200 | 创建已认证会话 |
| 登录凭证错误 | 401 | 认证失败 |
| 受保护路由未登录 | 401 | 需要完成登录 |
| POST 登录缺少或使用错误 CSRF token | 403 | 请求被 CSRF 保护拒绝 |
| POST 退出缺少或使用错误 CSRF token | 403 | 请求被 CSRF 保护拒绝 |
| 已登录访问 Hello | 200 | 正文为 Hello World |
| 成功退出 | 200 | 会话被清理 |
| 不在允许列表中的请求 | 403 | 默认请求规则拒绝访问 |

状态码取决于请求方法、凭证、CSRF token 和当前会话。

排查时同时记录请求方法、路径、状态码和响应正文。

不要只根据浏览器显示的错误页面判断后端行为。

## PowerShell 请求方式

README 的 Usage 部分提供完整的 PowerShell 会话示例。

示例使用 Invoke-RestMethod 发送 HTTP 请求。

- Invoke-RestMethod 可将 JSON 响应解析成 PowerShell 对象。
- SessionVariable 会创建可复用的 WebRequestSession。
- 该会话会在后续调用中保存 Cookie。
- URL encoded 表单字段使用 application/x-www-form-urlencoded。
- CSRF header 名称从 token 响应对象动态读取。
- 成功登录后发送 GET /api/hello。
- 获取新的 CSRF token 后发送退出 POST。
- 示例用异常处理确认退出后的 Hello 请求得到 401。
- 示例使用 Stop 错误偏好，在关键请求失败时终止。
- 如要调整服务端端口，需要一并更改 base URL。

运行脚本前，先在另一个终端启动 Spring Boot 服务。

使用相同的 PowerShell 会话变量运行登录、Hello 和退出请求。

不要在每个请求前重新获取或覆盖 Cookie session。

如果使用 Windows PowerShell 5.1 和 PowerShell 7，HTTP 异常对象细节可能
略有差异。以本项目已验证的示例为准，并确认最终状态码。

## Linux、macOS 和 curl 客户端

curl 客户端应使用 Cookie jar 保存 JSESSIONID。
首次请求 CSRF endpoint，并从 JSON 读取 headerName 和 token。
登录时发送 URL encoded 表单，并附带 Cookie 和 CSRF 请求头。
之后用同一 Cookie jar 调用 Hello。
退出前重新读取当前会话的 CSRF token。
用同一 Cookie jar POST /api/logout。
最后再次访问 Hello，确认状态为 401。
不要把密码写进 shell 历史。
不要把 token 或 Cookie 保存在公开日志。
默认服务只监听本机的 127.0.0.1:8080。

## Spring Security 配置说明

### 用户和密码编码

应用通过 InMemoryUserDetailsManager 创建 test 用户。
本地演示密码为 123456，保存前由 BCryptPasswordEncoder 编码。
用户和会话不会保存到数据库。
重启应用后需要重新登录。

### SecurityFilterChain

CSRF 保持启用，HTTP Basic 和请求缓存被禁用。
会话策略为 IF_REQUIRED。
GET /api/csrf 与 POST /api/login 可匿名访问。
GET /api/hello 要求认证。
未列出的请求默认拒绝。
登录成功和失败处理器返回 JSON。
未认证访问映射为 401，访问拒绝映射为 403。
退出会话会清除认证、使 session 失效并删除 JSESSIONID。

### application.yml

服务默认监听 127.0.0.1 的 8080 端口。
Session 超时为 30 分钟。
Cookie 设置 HttpOnly 和 SameSite=Lax。
Spring Security 日志级别为 INFO。
修改端口后同步修改客户端 base URL。
改变监听地址会影响可访问范围，应单独评估。

## 使用浏览器调试工具排查

- 打开浏览器开发者工具的 Network 面板。
- 先观察 GET /api/csrf 的状态码和 JSON。
- 检查响应是否设置或更新了 JSESSIONID。
- 观察 POST /api/login 的 Request Method。
- 检查 Form Data 中是否存在 username 和 password。
- 检查 Headers 是否包含返回的 CSRF header 名称。
- 检查请求是否携带会话 Cookie。
- 读取登录响应状态和 JSON 消息。
- 确认后续 GET /api/hello 使用同一 Cookie。
- 确认退出请求使用 POST 而不是 GET。
- 退出请求使用当前会话最新的 CSRF token。
- 观察退出后响应是否成功。
- 再调用 Hello 验证会话是否已注销。
- 不要把 Network 导出文件发送到公开渠道，除非删除 Cookie 和 token。
- 清除开发者工具里暴露的密码、Cookie 和 CSRF token。

## 集成测试说明

当前测试类为 SecurityIntegrationTest。

测试使用 SpringBootTest 启动真实嵌入式 Web 环境。

端口由测试服务器动态分配。

HttpClient 使用 CookieManager 保存会话 Cookie。

测试会解析 CSRF endpoint 返回的 JSON。

测试检查 headerName 和 token 非空。

测试使用 URL encoded 登录正文。

测试覆盖未认证 Hello 返回 401。

测试覆盖没有 CSRF token 的登录返回 403。

测试覆盖错误密码返回 401。

测试覆盖正确登录后 Hello 正文为 Hello World。

测试覆盖匿名客户端无法使用已认证客户端的会话。

测试覆盖 GET 方式访问退出不会注销会话。

测试覆盖没有 CSRF token 的退出返回 403。

测试覆盖成功退出后 Hello 返回 401。

### 运行 Maven 检查

```powershell
mvn test
```

### 打包应用

```powershell
mvn package
```

Maven 首次运行需要下载 Spring Boot 及测试依赖。

测试完成时查看 Maven 最后显示的 BUILD SUCCESS 或失败报告。

如果失败，首先查看失败的测试名称和 Spring context 日志。

不要只看终端输出的最后一行而忽略上方测试失败信息。

## 错误排查矩阵

| 现象 | 检查 |
| --- | --- |
| 连接被拒绝 | 确认应用启动且主机端口正确 |
| Hello 返回 401 | 检查登录状态和 JSESSIONID |
| 登录返回 401 | 检查 username 和 password |
| 登录返回 403 | 重新获取 token 和 Cookie |
| 退出返回 403 | 使用当前会话的新 token 发 POST |
| Hello 返回 JSON 以外的内容 | 确认访问 /api/hello |
| Maven 编译失败 | 确认使用 JDK 17 |
| 依赖无法下载 | 检查 Maven 网络和代理配置 |
| 8080 已占用 | 停止冲突进程或换端口 |
| 浏览器跨源失败 | 项目当前没有配置 CORS |

排查时记录请求方法、路径、状态和响应，不要只根据浏览器错误页判断。
登录失败不会创建已认证会话。CSRF 失败也不会完成登录或退出。

## 本地配置与数据边界

- 用户和密码是用于本地演示的固定值。
- 用户账户保存在内存。
- 用户密码以 BCrypt 编码后存入内存用户对象。
- 会话数据由 Spring Security 和 Servlet 容器管理。
- 本项目不配置用户数据库。
- 本项目不提供注册、找回密码或用户管理接口。
- 本项目不提供访问令牌或 OAuth 流程。
- 本项目不启用 HTTP Basic。
- 本项目不公开除白名单端点外的 API。
- 本项目只绑定本机回环地址。
- 应用日志级别为 INFO。
- 密码和 CSRF token 不应写入提交记录。
- 终端截图中应遮住 Cookie、token 和密码。
- 浏览器导出的 HAR 文件可能包含这些凭证。
- 分享 HAR 前应移除敏感请求头和响应头。
- 本 README 中的账户只能用于本地验证。

## 扩展端点前的安全检查

如果增加新的 HTTP 路径，应同步评估 SecurityConfig 和测试。

- 明确允许的 HTTP 方法和路径。
- 明确路径是否需要匿名访问。
- 明确是否需要已认证用户。
- 明确是否需要角色或权限检查。
- 对修改状态的 POST、PUT、PATCH 和 DELETE 保留 CSRF。
- 只对安全的只读请求使用 GET。
- 不要用 GET 执行退出或数据修改。
- 使用具体请求匹配规则。
- 保持未匹配请求默认拒绝。
- 为拒绝和认证失败返回一致的响应格式。
- 为成功响应定义状态码和 Content-Type。
- 为新路径新增匿名访问和已认证访问测试。
- 测试无 Cookie、无 token、错误 token 和正确凭证。
- 测试无权限用户和不存在的路径。
- 验证浏览器客户端能够保留 Cookie。
- 检查日志不包含凭证或 token。

## 生产化差距说明

这是一个本地认证示例，账户保存在内存中。
它没有用户数据库、注册、密码重置或访问令牌。
它没有账号锁定、速率限制和暴力破解防护。
它没有管理员权限、审计页面或密钥管理方案。
它没有 HTTPS 终止代理或生产部署配置。
不要把示例账户部署到公网。
需要扩展身份体系时，应单独设计并测试。

## 代码审阅清单

- GET /api/csrf 仍可在登录前访问。
- POST /api/login 仍要求 CSRF token。
- /api/hello 仍然要求认证。
- 任何未列入允许规则的路径仍会被拒绝。
- 登录成功和失败都返回约定的 JSON。
- 认证失败返回 HTTP 401。
- CSRF 拒绝返回 HTTP 403。
- 退出只接受正确的 HTTP 方法。
- 退出成功使会话失效并清除认证。
- Session Cookie 保持 HttpOnly。
- 新路由有最小权限规则。
- 测试覆盖匿名和已登录请求。
- 测试覆盖 Cookie 管理。
- 测试覆盖 CSRF token 缺失和有效两种情况。
- 文档示例仍与当前路径和字段一致。
- 错误响应不包含密码、token 或堆栈。
- 改变端口时同步更新运行说明。


## 同源浏览器客户端示例

如果把浏览器界面与该 API 部署在同一个来源，可以用 fetch 复用浏览器 Cookie。
以下示例演示请求顺序。该项目本身没有提供这段登录界面代码。

```javascript
async function readCsrfToken() {
  const response = await fetch("/api/csrf", {
    credentials: "same-origin"
  });

  if (!response.ok) {
    throw new Error("Could not read the CSRF token");
  }

  return response.json();
}

async function signIn(username, password) {
  const csrf = await readCsrfToken();
  const headers = new Headers();
  headers.set(csrf.headerName, csrf.token);
  headers.set("Content-Type", "application/x-www-form-urlencoded");

  return fetch("/api/login", {
    method: "POST",
    credentials: "same-origin",
    headers,
    body: new URLSearchParams({ username, password })
  });
}

async function readHello() {
  return fetch("/api/hello", {
    credentials: "same-origin"
  });
}
```

登出时先通过 readCsrfToken 获取当前 token，再对 /api/logout 发送 POST。
该代码依赖同源 Cookie 策略。跨来源部署还需要单独设计 CORS 与 Cookie 属性。

## 手动 API 验证矩阵

| 顺序 | 请求 | Cookie | CSRF | 预期 |
| ---: | --- | --- | --- | --- |
| 1 | GET /api/hello | 无 | 不适用 | 401 |
| 2 | GET /api/csrf | 保存响应 Cookie | 返回 token | 200 |
| 3 | POST /api/login，正确凭证 | 复用 Cookie | 动态 header | 200 |
| 4 | GET /api/hello | 已登录 Cookie | GET 不需要 | 200，纯文本 |
| 5 | GET /api/csrf | 同一 Cookie | 更新 token | 200 |
| 6 | POST /api/logout | 同一 Cookie | 动态 header | 200 |
| 7 | GET /api/hello | 原 Cookie | GET 不需要 | 401 |

每个步骤都要检查状态码和响应内容。

如果第 2 步没有返回 Cookie，后续步骤无法共享会话。

如果第 3 步失败，先检查表单编码和 token header。

不要跳过第 6 步 CSRF 获取后直接发退出请求。

## 常见客户端错误

- 将 JSON 请求体发送到 URL encoded 登录接口。
- 将 token 放进表单而不是请求头。
- 使用固定的 CSRF header 名称而忽略服务端返回值。
- 只保存 token，却不保存 HTTP session Cookie。
- 登录后换了一个没有 Cookie 的 HTTP 客户端。
- 对登录成功只检查响应体，不检查状态码。
- 认为 GET /api/logout 可以结束会话。
- 使用登录前的旧 token 退出当前会话。
- 在错误凭证后仍把客户端标为已登录。
- 将所有 403 都解释成密码错误。
- 将所有 401 都解释成 CSRF 错误。
- 在共享日志里保存密码或 JSESSIONID。
- 在跨来源客户端里忘记明确 Cookie 策略。
- 访问错误端口却继续使用旧 Cookie jar。
- 将示例账户当作真实用户认证系统。

## Session Cookie 生命周期

首次访问 CSRF 路径时，服务端可能创建会话 Cookie。

登录成功后，客户端必须接受响应中的 Cookie 更新。

之后的认证判断依赖同一个会话。

会话的默认超时为三十分钟。

Cookie 带有 HttpOnly 属性，页面脚本不能直接读取 Cookie 值。

SameSite=Lax 为浏览器跨站请求提供基础限制。

服务器绑定本机回环地址，不默认提供远程访问。

退出会使服务端 session 失效，并删除 JSESSIONID。

退出后，持有旧 Cookie 的客户端不应继续通过认证。

浏览器标签关闭并不等同于向服务端发送 logout 请求。


## Contributing

Run `mvn test` to check changes. Add relevant login, logout, or CSRF cases to `SecurityIntegrationTest.java` when modifying session behavior.

## License

The project license is currently undeclared.
