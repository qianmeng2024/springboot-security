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

## Contributing

Run `mvn test` to check changes. Add relevant login, logout, or CSRF cases to `SecurityIntegrationTest.java` when modifying session behavior.

## License

The project license is currently undeclared.
