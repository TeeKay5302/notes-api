# Team Notes API

Java 21 and the included Maven wrapper are required. The first build downloads Maven and project dependencies.

| Task | Windows PowerShell | Linux or macOS |
| --- | --- | --- |
| Run tests | `.\mvnw.cmd test` | `./mvnw test` |
| Start the service | `.\mvnw.cmd spring-boot:run` | `./mvnw spring-boot:run` |

If Java is installed locally in `.jdk`, set `$env:JAVA_HOME = "$PWD\.jdk"` in PowerShell before running the wrapper.
