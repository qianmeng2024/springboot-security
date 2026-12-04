# Spring Boot Security

A Spring Boot 3.2.0 application with username and password login and a protected `Hello World` endpoint. It listens on `127.0.0.1:8080` and uses a fixed in-memory account for local testing.

## Run locally

Install JDK 17 and Maven 3.6.3 or later. From the project directory, run the tests and start the application in separate commands.

```powershell
mvn test
mvn spring-boot:run
```

## API

| Request | Result |
| --- | --- |
| `GET /api/csrf` | Returns `headerName` and `token` for the current session. Authentication is optional. |
| `POST /api/login` | Accepts `username` and `password` as URL-encoded form fields. A successful login returns `200` and establishes an authenticated session. Incorrect credentials return `401`. |
| `GET /api/hello` | Returns `200` and the exact `text/plain` body `Hello World` with an authenticated session. Without one, it returns `401`. |
| `POST /api/logout` | Returns `200` and invalidates the session. |

The login and logout requests require the CSRF header and the same session cookie used when retrieving the token. A missing or invalid token returns `403`.

## Try the API in PowerShell

Keep the server running and open another terminal. `-SessionVariable` saves the session in memory so `-WebSession` can reuse its cookie.

```powershell
$securityBase = 'http://127.0.0.1:8080'
$securityCsrf = Invoke-RestMethod -Uri "$securityBase/api/csrf" -SessionVariable securitySession
$securityHeaders = @{}
$securityHeaders[$securityCsrf.headerName] = $securityCsrf.token

Invoke-RestMethod -Method Post -Uri "$securityBase/api/login" -WebSession $securitySession `
    -Headers $securityHeaders -ContentType 'application/x-www-form-urlencoded' `
    -Body @{ username = 'test'; password = '123456' }

Invoke-RestMethod -Uri "$securityBase/api/hello" -WebSession $securitySession
```

The final command prints `Hello World`. Retrieve a fresh CSRF token after logging in, then send it with the logout request.

```powershell
$securityCsrf = Invoke-RestMethod -Uri "$securityBase/api/csrf" -WebSession $securitySession
$securityHeaders = @{}
$securityHeaders[$securityCsrf.headerName] = $securityCsrf.token

Invoke-RestMethod -Method Post -Uri "$securityBase/api/logout" -WebSession $securitySession `
    -Headers $securityHeaders
```

A subsequent `GET /api/hello` using that session returns `401`.
