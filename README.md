# Spring Boot Security

## 概述

基于 Spring Boot 3.2.0 的服务，使用会话登录，并提供受保护的 `Hello World` 接口。

## 安装

安装 JDK 17 和 Maven 3.6.3 或更高版本，然后打开包含 `pom.xml` 的目录。Maven 会在首次构建或运行时下载依赖。

## 使用

在项目目录中启动服务。

```powershell
mvn spring-boot:run
```

通过已认证会话调用 `GET /api/hello` 会返回纯文本 `Hello World`。未认证时返回 `401`。登录接口接收经过 URL 编码的表单字段。登录和登出时，需要传入从 `GET /api/csrf` 获取的 CSRF 令牌请求头和会话 Cookie。令牌缺失或无效时返回 `403`。

服务在 `127.0.0.1:8080` 运行后，另开一个 PowerShell 终端，使用内置测试账户运行下面的示例。示例会在登录后重新获取 CSRF 令牌。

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

## 参与贡献

运行 `mvn test` 检查修改。更改会话行为时，在 `SecurityIntegrationTest.java` 中添加相应的登录、登出或 CSRF 测试用例。

## 许可证

项目尚未声明许可证。
