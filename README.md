# Team Notes API

A Spring Boot REST service for small teams. Each team has its own collection of notes. Any member can create, read, edit or delete a note. Edits preserve the original author. If two people edit the same version, the first save wins and the other person receives a conflict.

## Run locally

Use JDK 21. The Maven wrapper downloads Maven and the project dependencies on the first build. No separate database installation is needed.

| From the repository root | Windows PowerShell | Linux or macOS |
| --- | --- | --- |
| Build and run tests | `.\mvnw.cmd clean verify` | `./mvnw clean verify` |
| Start the API | `.\mvnw.cmd spring-boot:run` | `./mvnw spring-boot:run` |

If Java is missing from your path, set `JAVA_HOME` to the JDK directory. The service listens on `http://127.0.0.1:8080`. If port 8080 is busy, set `$env:SERVER_PORT = '18080'` in PowerShell or `export SERVER_PORT=18080` in a Unix shell before starting. Use the same port in the example below.

Notes persist in `./data` relative to the working directory. Start the service from the same directory to reopen the database. Tests use a separate in-memory database.

## Try a shared edit

The demo accounts are for local use only. They use HTTP Basic authentication and have fixed memberships.

| Username | Password | Teams |
| --- | --- | --- |
| alice | alice-demo | Engineering (1) |
| bob | bob-demo | Engineering (1), Design (2) |
| carol | carol-demo | Design (2) |

In a second PowerShell terminal, have Alice create an Engineering note and Bob edit it.

```powershell
$base = 'http://127.0.0.1:8080'
function Get-DemoHeaders($name) {
    $token = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("${name}:${name}-demo"))
    return @{ Authorization = "Basic $token"; 'X-Notes-Client' = '1' }
}

$alice = Get-DemoHeaders alice
$bob = Get-DemoHeaders bob
Invoke-RestMethod "$base/teams" -Headers $alice

$notes = "$base/teams/1/notes"
$draft = @{ title = 'Release'; content = 'Draft' } | ConvertTo-Json
$note = Invoke-RestMethod $notes -Method Post -Headers $alice -ContentType application/json -Body $draft
$url = "$notes/$($note.id)"

$edit = @{ title = 'Release'; content = 'Reviewed'; version = $note.version } | ConvertTo-Json
$updated = Invoke-RestMethod $url -Method Put -Headers $bob -ContentType application/json -Body $edit
Invoke-RestMethod $url -Headers $alice
```

Alice should see `content` set to `Reviewed`, `author` set to `alice` and `version` set to `1`. To check conflict handling, resend the original edit. This optional step intentionally returns `409 Conflict` because `$edit` still carries version 0.

```powershell
Invoke-RestMethod $url -Method Put -Headers $bob -ContentType application/json -Body $edit
```

Delete the sample note using the version from Bob's successful edit.

```powershell
Invoke-RestMethod "$($url)?version=$($updated.version)" -Headers $alice -Method Delete
```

## HTTP contract

Authenticate every request. Include `X-Notes-Client: 1` on writes and use `application/json` for POST and PUT. Ordinary cross-origin HTML forms cannot set the custom header. The header is public and does not identify the caller.

| Method | Path | Success |
| --- | --- | --- |
| GET | `/teams` | 200, caller's teams |
| GET | `/teams/{teamId}/notes?page=0&size=20` | 200, most recently edited first, then highest ID |
| POST | `/teams/{teamId}/notes` | 201, note and `Location` header |
| GET | `/teams/{teamId}/notes/{id}` | 200, note |
| PUT | `/teams/{teamId}/notes/{id}` | 200, updated note |
| DELETE | `/teams/{teamId}/notes/{id}?version={version}` | 204, empty response |

- POST requires a nonblank `title` (up to 200 characters before trimming) and `content` (up to 20,000 characters, empty allowed).
- Each note includes `id`, `teamId`, `author`, `title`, `content`, UTC timestamps `createdAt` and `updatedAt`, and a `version` starting at 0.
- PUT replaces both text fields. Send the last version you read in the PUT body or as the DELETE query parameter.
- Pages start at 0 and go up to 1,000,000. Page size defaults to 20 and accepts 1–100. Edits can move notes between pages.

Invalid fields return `400`, missing or invalid credentials return `401`, and a missing write header returns `403`. Inaccessible teams and missing notes return `404`. On `409`, fetch the latest note and reconcile the changes before retrying.

## Design decisions

1. **Team isolation.** The service checks membership for each note operation, then looks up notes by both team ID and note ID. This costs one extra query. It also means Bob cannot edit an Engineering note through a Design URL, even though he belongs to both teams.
2. **Concurrent edits.** A client can spend minutes drafting an edit without holding a database lock. The service compares the submitted version with the stored version. JPA's `@Version` catches a second writer who commits between that check and the database write. The service flushes the update before returning the new version. Clients handle conflicts explicitly.
3. **Local storage.** File-backed H2 lets one service instance host several teams without Docker or an external database. Notes survive normal restarts. With the default write delay, stopping the process immediately after a successful edit could bring back the previous version on restart. I set `WRITE_DELAY=0` so H2 flushes at commit. This adds disk I/O to writes, a reasonable tradeoff for small teams.

## Verification and next steps

The tests exercise shared edits, team isolation, stale updates and deletes, authentication, validation and pagination against in-memory H2. A temporary file database verifies the write delay setting. One test sends a real HTTP request because MockMvc alone missed a case where the server returned `401` instead of `403` for a missing write header.

With more time, I would prioritize three changes.

- **Storage.** Move to PostgreSQL for multiple service instances, replace startup SQL with versioned migrations, and test backup recovery. I would run the integration suite against PostgreSQL before switching.
- **Identity.** Replace the demo accounts with an identity provider, require HTTPS and let teams manage membership.
- **Recovery.** Keep revision history so members can restore a deleted note or recover an earlier edit. Version checks prevent stale writes but cannot undo an intentional save.

Search, rich text and real-time editing are outside the scope of this version.
