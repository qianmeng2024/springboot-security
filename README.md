# Spring Boot Security

## Overview

Spring Boot 3.2.0 service with session-based login and a protected `Hello World` endpoint.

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

## Contributing

Run `mvn test` to check changes. Add relevant login, logout, or CSRF cases to `SecurityIntegrationTest.java` when modifying session behavior.

## License

The project license is currently undeclared.
