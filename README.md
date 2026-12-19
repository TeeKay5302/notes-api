# Team Notes API

A small team shares one collection of notes. Every member can create, read, edit and delete any note in that team. The original author stays on the note after a teammate edits it.

## Run locally

Use JDK 21 and the checked-in Maven wrapper. The first build downloads Maven and dependencies. No database server is required.

| From the repository root | Windows PowerShell | Linux or macOS |
| --- | --- | --- |
| Build and run tests | `.\mvnw.cmd clean verify` | `./mvnw clean verify` |
| Start the API | `.\mvnw.cmd spring-boot:run` | `./mvnw spring-boot:run` |

Set `JAVA_HOME` to your JDK if Java is missing from PATH. For a local JDK in `.jdk`, use `$env:JAVA_HOME = "$PWD\.jdk"` in PowerShell. The JDK itself is excluded from Git.

The service listens on http://127.0.0.1:8080. If that port is busy, set the `SERVER_PORT` environment variable before starting and update the example URL. Run from the same directory to reopen the same database. Tests use a separate in-memory database.

### Try a shared edit in PowerShell

Start the app, then use a second terminal. These commands use the ID and version returned by the server.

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
$note = Invoke-RestMethod $notes -Method Post -Headers $alice -ContentType application/json -Body '{"title":"Release","content":"Draft"}'
$url = "$notes/$($note.id)"
$edit = @{ title='Release'; content='Reviewed'; version=$note.version } | ConvertTo-Json
$updated = Invoke-RestMethod $url -Method Put -Headers $bob -ContentType application/json -Body $edit
Invoke-RestMethod $url -Headers $alice
Invoke-RestMethod "$($url)?version=$($updated.version)" -Headers $alice -Method Delete
```

Alice should see the content `Reviewed`, author `alice` and version `1` before the delete. Repeat the PUT with the original body before deleting to reproduce a stale edit (409).

## HTTP contract

Use HTTP Basic for all requests. Include `X-Notes-Client: 1` on writes and use `application/json` for POST and PUT. The custom header prevents ordinary cross-origin form submissions while cross-origin access is disabled. It is public and provides no authentication.

| Demo login | Password | Teams |
| --- | --- | --- |
| alice | alice-demo | 1 Engineering |
| bob | bob-demo | 1 Engineering, 2 Design |
| carol | carol-demo | 2 Design |

| Method | Path | Success |
| --- | --- | --- |
| GET | `/teams` | 200, caller's teams |
| GET | `/teams/{teamId}/notes?page=0&size=20` | 200, array ordered by latest edit then descending ID |
| POST | `/teams/{teamId}/notes` | 201, note and Location header |
| GET | `/teams/{teamId}/notes/{id}` | 200, note |
| PUT | `/teams/{teamId}/notes/{id}` | 200, updated note |
| DELETE | `/teams/{teamId}/notes/{id}?version=1` | 204, empty response |

- POST requires a nonblank `title` (up to 200 characters before trimming) and `content` (up to 20,000 characters, empty allowed). PUT replaces both and requires the last observed nonnegative integer `version`.
- Each note also includes `id`, `teamId`, `author`, `createdAt` and `updatedAt`. Timestamps are UTC. New notes start at version 0.
- Page numbers start at 0 and are capped at 1,000,000. Size defaults to 20 and accepts 1–100. Concurrent edits can move notes between pages.
- Expect 400 for invalid fields, 401 for missing or invalid credentials, 403 for a missing write header, and 404 for inaccessible teams or missing notes. A stale version returns 409. Fetch the latest note and reconcile changes before retrying.

## Design decisions

1. **Enforce sharing at the team boundary.** The service checks membership using the authenticated username and scopes note lookups by both team and note ID. Even Bob, who belongs to both teams, cannot address a team 1 note through team 2. This costs one membership query per operation. A 404 keeps private team existence hidden.
2. **Protect edits without holding locks while people type.** The submitted version catches edits made since the client last read the note. JPA's version column catches writes that race after that check. Flushing before returning the response gives the client the new version. Clients must resolve conflicts themselves.
3. **Use file-backed H2 for a self-contained demo.** Reviewers can run the service with Java and the Maven wrapper, without provisioning a database or starting Docker. One app instance can serve multiple teams from the same local database in `./data`; team isolation comes from membership checks, not separate databases. The tradeoff is that storage lives with that instance. Notes survive normal restarts, but a forced process kill immediately after a successful write can lose the latest change. I would not deploy this configuration for production data.

## Verification and next steps

The integration tests exercise the MVC and security filters against H2. They cover collaboration, unauthorized access, team ID mismatches, stale writes and deletes, authentication, validation and pagination. A real HTTP regression test checks that a missing write header produces the documented 403.

- **Storage:** For a shared production deployment, use PostgreSQL so app instances share one authoritative database. Replace demo schema initialization with versioned migrations, configure backups and test restores, and rerun the integration tests against PostgreSQL. The current suite verifies H2, not PostgreSQL compatibility.
- **Identity:** The loopback demo uses public sample passwords and a fixed team roster. Before deployment, remove those accounts and startup seeding, use an identity provider over HTTPS, and support membership changes.
- **Collaboration:** Version checks prevent silent overwrites but do not merge concurrent edits. Add revision history and restore before relying on the service for important documents. Search, rich text and real-time editing are out of scope for this version.
