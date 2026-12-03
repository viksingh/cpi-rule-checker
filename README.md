# CPI Rule Checker

A command-line tool (pure Java 17, no runtime dependencies) that checks **SAP BTP Integration Suite
iFlow downloads** against a set of SAP Integration Suite development guidelines
(section numbers in the rule catalogue refer to the guideline document the rules were derived from).
It reads the ZIP you download from the Integration Suite Web UI, parses the BPMN model (`.iflw`),
scripts, mappings and `parameters.prop`, and reports every violation with the guideline section and a fix.

## What it accepts

| Input | Example |
|---|---|
| Single iFlow download | `Ariba to S4HANA Create Invoice.zip` (contains `META-INF/MANIFEST.MF` and `src/main/resources/scenarioflows/integrationflow/*.iflw`) |
| Integration Package export | package ZIP with `resources.cnt` and `<id>_content` entries; package name is read so package naming rules apply |
| A ZIP of ZIPs, or a folder | every `.zip` inside is scanned recursively (up to 5 levels deep) |

Externalized parameters (`{{param}}`) are resolved from `parameters.prop`, so a Run Once timer, Basic
auth, or `http://` address hidden behind a parameter is still caught.

## Build

```bash
./mvnw package    # or: mvn package
```

This produces `target/cpi-rule-checker.jar` (and runs the unit tests).

## Run in a GitHub dev container / Codespace

The repo ships a [`.devcontainer`](.devcontainer/devcontainer.json) (Java 17 + Maven). Open it with
**Code → Codespaces → Create codespace on main**, or **Dev Containers: Reopen in Container** in VS Code.
The jar is built automatically when the container is created.

1. Drag your downloaded iFlow / package ZIPs into the `input/` folder (its contents are git-ignored).
2. Run the checker:

   ```bash
   ./cpi-rule-checker -f text,html,csv -o reports input/
   ```

3. Open `reports/guideline-report.html`: right-click → **Open with Live Server**, or right-click → **Download**.

`./cpi-rule-checker` is a small wrapper that builds the jar if it is missing and passes all options through.

### Claude Code in the container

The dev container installs the [Claude Code](https://code.claude.com/docs/en/devcontainer.md) CLI and VS Code extension.
Log in once from the terminal with `claude auth login`: press `c` to copy the login URL, sign in in a browser tab and
paste the code back. If the browser ends on a failing `http://localhost:<port>/callback?...` page, run
`curl "<that full URL>"` in a second terminal while the login is still waiting.

To stay logged in across rebuilds, run `claude setup-token` once and save the token as a Codespaces secret named
`CLAUDE_CODE_OAUTH_TOKEN` (GitHub, Settings, Codespaces, Secrets) with access to this repository.

Without building, you can also download `cpi-rule-checker.jar` from the
[latest release](https://github.com/viksingh/cpi-rule-checker/releases/latest) and run `java -jar cpi-rule-checker.jar ...` (Java 17+).

No Java on the machine? The release also has a zip per system (`...-windows-x64.zip`, `...-mac-aarch64.zip`,
`...-mac-x64.zip`, `...-linux-x64.zip`) that bundles a small Java runtime. Unzip it and run
`cpi-rule-checker.bat` (Windows) or `./cpi-rule-checker` (macOS/Linux) with the usual options.
To build these zips yourself, run `./package-standalone.sh` (output in `target/dist/`).

## Run on Windows without Java

1. Download `cpi-rule-checker-<version>-windows-x64.zip` from the
   [latest release](https://github.com/viksingh/cpi-rule-checker/releases/latest).
2. Right-click the zip, choose **Properties**, tick **Unblock** if it is shown and click **OK**
   (this avoids SmartScreen warnings about a downloaded file).
3. Right-click the zip, choose **Extract All…** and extract it, e.g. to `C:\tools\`.
4. Open the extracted folder in Explorer, type `cmd` in the address bar and press Enter.
   Don't double-click the `.bat`: it needs arguments, so the window just flashes and closes.

Check that it runs without Java installed:

```bat
where java
cpi-rule-checker.bat --help
cpi-rule-checker.bat --list-rules
```

If `where java` says "Could not find files" and `--help` still prints the usage, the bundled runtime is working.

Check a real iFlow. In Integration Suite, **Download** an iFlow (or **Export** a whole package) as a zip, then:

```bat
cpi-rule-checker.bat "C:\Users\you\Downloads\My iFlow.zip"
```

Put paths with spaces in quotes. For an HTML report:

```bat
cpi-rule-checker.bat -f text,html -o reports "C:\Users\you\Downloads\My iFlow.zip"
start reports\guideline-report.html
```

You can also pass a folder of iFlow or package zips. The exit code is `1` when there are ERROR findings and `0`
otherwise (change the threshold with `--fail-on`); check it with `echo %ERRORLEVEL%`.

In PowerShell, prefix the command with `.\` (e.g. `.\cpi-rule-checker.bat --help`) and use `$LASTEXITCODE`
instead of `%ERRORLEVEL%`.

## Run

```bash
java -jar target/cpi-rule-checker.jar "MyCompany HR Employees.zip"
```

```bash
java -jar target/cpi-rule-checker.jar -f text,html,csv,json -o reports downloads/
```

| Option | Meaning |
|---|---|
| `-f, --format` | `text`, `html`, `json`, `csv` (comma separated; default `text` on the console) |
| `-o, --output` | folder for html/json/csv files (default: current folder) |
| `-n, --name` | report file base name (default `guideline-report`) |
| `-c, --config` | `.properties` file that overrides rule settings / naming patterns |
| `--min-severity` | drop findings below `ERROR`, `WARNING` or `INFO` |
| `--fail-on` | exit code `1` when a finding of this severity or worse exists (`ERROR` default, `NONE` to always exit `0`) - handy as a CI quality gate |
| `--disable` | comma separated rule ids to skip, e.g. `IFL-NAM-002,IFL-LAY-003` |
| `--list-rules` | print the rule catalogue |

Exit codes: `0` clean, `1` findings at/above `--fail-on`, `2` bad arguments, `3` unexpected error.

### Reports

* **text** - console summary grouped by iFlow with `PASS` / `WARN` / `FAIL` status
* **html** - single self-contained page: summary cards, per-iFlow status table, findings filterable by severity and free text, rule catalogue (light/dark aware)
* **csv** - one row per finding, opens directly in Excel
* **json** - for pipelines/dashboards

## Configuration

All rules can be switched off or re-graded, and every naming convention is a regular expression.
Copy [`src/main/resources/default-rules.properties`](src/main/resources/default-rules.properties), change what you need, and pass it with `-c`:

```properties
# treat Basic authentication as a blocker
rule.IFL-SEC-001.severity = ERROR
# layout direction is advisory only for now
rule.IFL-LAY-003.enabled = false
# company prefix for custom packages
naming.package.pattern = ^MyCompany( \\S+)+$
process.maxSteps = 10
```

## Rule catalogue

| Rule | Default | Guideline section | Check |
|---|---|---|---|
| IFL-PROC-001 | ERROR | 4.4.3 / 4.6 Integration Process | More than 10 flow steps require a Local Integration Process |
| IFL-PROC-002 | WARNING | 4.6 Layout of Integration Flows | Process still too large - modularize further |
| IFL-EVT-001 | ERROR | 4.4.4 Integration Flow Steps - Event | Timer Start Event must not be set to 'Run Once' (also via `{{param}}`) |
| IFL-ERR-001 | ERROR | 4.11.2 Exception Handling | Integration Process must have an Exception Subprocess |
| IFL-ERR-002 | ERROR | 4.11.2 Exception Handling | Each Local Integration Process must have its own Exception Subprocess |
| IFL-ERR-003 | WARNING | 4.11.2 Exception Handling | Exception Subprocess must contain handling steps |
| IFL-ERR-004 | WARNING | 4.11 Alerting and Error Handling | Errors must be forwarded to the common alerting iFlow (Alert Notification) |
| IFL-ERR-005 | WARNING | 4.11.2 Exception Handling | Asynchronous iFlows (timer / JMS / XI / SFTP ...) must end the Exception Subprocess with Error End, not End Message |
| IFL-ERR-006 | INFO | 4.11.2 Exception Handling | Error details passed to alerting include exception message, stack trace and MPL ID |
| IFL-RES-001 | WARNING | 4.16.10 / 4.6 Readability | Unused XSD / WSDL / EDMX files left in the bundle |
| IFL-MOD-001 | ERROR | 4.7 Modularization and Re-usability | ProcessDirect receiver must not call a sender of the same iFlow |
| IFL-LAY-001 | WARNING | 4.16.4 / 4.6 Layout | Senders on the left, receivers on the right of the Integration Process |
| IFL-LAY-002 | WARNING | 4.6 Layout of Integration Flows | Avoid overlapping process steps |
| IFL-LAY-003 | INFO | 4.6 Layout of Integration Flows | Flow direction must be left-to-right and top-to-bottom |
| IFL-VER-001 | WARNING | 4.9 Versioning Standards | Version must follow MAJOR.MINOR.PATCH starting at 1.0.0 |
| IFL-PER-001 | ERROR | 4.4.8 Persistence / 4.9 Versioning | Data Store and Variables must not use 'Global' visibility |
| IFL-PER-002 | WARNING | 4.4.8 Persistence | Data Store / Variables expiration must be a fixed number of days |
| IFL-PER-003 | INFO | 4.17 Storing Payloads | Data Store payloads should be encrypted if they contain sensitive data |
| IFL-PER-004 | INFO | 4.17 Storing Payloads | Persist step stores payloads in the tenant database |
| IFL-SEC-001 | WARNING | 4.4.2 Participants / 4.14 Security Setup | Avoid Basic authentication (prefer client certificate, then OAuth 2.0) |
| IFL-SEC-002 | ERROR | 4.14 Security Setup | Integration traffic must be secured via SSL (no `http://` to the Internet) |
| IFL-SEC-003 | WARNING | 4.14 Security Setup (SAP Note 2510236) | Cloud Connector calls must use `http://` (tunnel is already secured) |
| IFL-SEC-004 | WARNING | 3.2 Environment Segregation via Cloud Connector | On-Premise connections must specify the Cloud Connector Location ID |
| IFL-SEC-005 | WARNING | 4.14 / 4.14.1 Client Certificate-Based Authentication | Certificates must not be imported directly into the iFlow |
| IFL-SEC-006 | ERROR | 4.14 Security Setup | No hard-coded credentials in scripts |
| IFL-SEC-007 | WARNING | 4.4.2 Participants | Inbound (sender) channels must require authentication |
| IFL-ADP-001 | INFO | 2.6.4 Custom Adapter Development | Non-SAP / custom adapters require Integration Architect approval |
| IFL-EXT-001 | WARNING | 4.8 Externalize volatile iFlow configurations | Environment-specific adapter values (host, URL, e-mail, credential, location) must be externalized |
| IFL-EXT-002 | INFO | 4.8 Externalize volatile iFlow configurations | Timeouts and payload size limits should be configurable |
| IFL-EXT-003 | WARNING | 4.8 Externalize volatile iFlow configurations | Custom iFlows must use externalized parameters |
| IFL-SCR-001 | INFO | 4.4.5 Transformation - Script | Groovy is preferred over JavaScript |
| IFL-SCR-002 | WARNING | 4.4.11.1 JavaScript and Groovy considerations | Stream the body into XmlSlurper/XmlParser instead of converting it to String |
| IFL-SCR-003 | WARNING | 4.4.11.1 JavaScript and Groovy considerations | Avoid binding (script-global) variables in Groovy |
| IFL-SCR-004 | WARNING | 4.16.10 Scripts | Scripts must be commented |
| IFL-SCR-005 | WARNING | 4.16.10 Scripts | Test / unused scripts must be removed before promotion |
| IFL-SCR-006 | INFO | 4.7.3 Script Collection | Identical scripts copied into several iFlows belong in a Script Collection |
| IFL-LOG-001 | WARNING | 4.12.2 Payload Logging | Payload logging must be switchable via an externalized parameter |
| IFL-LOG-002 | WARNING | 4.12.2 Payload Logging | Payload logging must not be used more than once per iFlow (error handling excluded) |
| IFL-NAM-001 | WARNING | 4.16 Naming Convention | Flow steps must not keep default names |
| IFL-NAM-002 | WARNING | 4.16.4 Integration Flow | iFlow name: `<Source> to <Target> <Operation> <Object>[_<Env>]` (playpen: `<Developer>_<Name>`) |
| IFL-NAM-003 | WARNING | 4.16.10 Connectors | Channel name: `<Object\|Description>_<AdapterType>_<Sender\|Receiver>` |
| IFL-NAM-004 | WARNING | 4.16.7 Sender/Receiver | Participants named after the business system, without tier or SID |
| IFL-NAM-005 | WARNING | 4.16.9 Mapping | Mapping name: `<Source...>_to_<Target...>` |
| IFL-NAM-006 | WARNING | 4.16.11 Endpoints | Endpoint address: `/<version>/<ProcessName>` |
| IFL-NAM-007 | WARNING | 4.16.12 Message Queues | JMS queue name: `JMS_<ProcessName>` |
| IFL-NAM-008 | WARNING | 4.16.13 / 4.16.14 Persistence and Variables | Data Store / Persist / Variables step naming |
| IFL-NAM-009 | WARNING | 4.16.10 Scripts | Script name: `<Function>` in UpperCamelCase |
| IFL-NAM-010 | WARNING | 4.16.8 Process | Local Integration Process / Exception Subprocess must have descriptive names |
| IFL-PRF-001 | ERROR | 4.17 Aggregator | Never use an Aggregator inside a sub-process |
| IFL-PRF-002 | WARNING | 4.17 Multicasting | No Data Store / Variables access within a parallel multicast |
| IFL-PRF-003 | INFO | 4.15.2 Multicast Pattern / 4.17 Multicasting | Avoid multicast where possible; consider re-startability |
| IFL-PRF-004 | INFO | 4.17 Enable Streaming | Enable streaming on splitters |
| IFL-PRF-005 | INFO | 4.17 XPATHs | Use absolute XPath expressions instead of relative (`//`) ones |
| IFL-PRF-006 | WARNING | 4.6 Layout / 4.17 Avoid writing large message parts | Do not copy the whole message into a header (property: INFO) |
| IFL-PRF-007 | INFO | 4.17 Mapping | Prefer one mapping over several sequential mappings |
| IFL-PRF-008 | INFO | 4.17 Byte vs String | Use ByteArray instead of String as XSLT output |
| IFL-TRX-001 | WARNING | 4.17 Transaction handling | Avoid mixing JDBC and JMS transactions |
| IFL-TRX-002 | INFO | 4.17 Transaction handling | Use a single JMS transaction when several JMS components are used |
| IFL-HDR-001 | INFO | 4.17 SAP_ApplicationID | Populate SAP_ApplicationID to identify messages |
| PKG-NAM-001 | WARNING | 4.16.2 / 4.16.3 Integration Packages | Package name: `<Company> <FunctionalArea> <Scenario>[_<Env>]` or playpen `Z*` |
| PKG-NAM-002 | WARNING | 4.16.6 Value Mapping | Value Mapping name: `VM <Source> to <Target> <Conversion>` |

### Not checkable from the iFlow ZIP

These guideline items need tenant/runtime data or human judgement and stay part of the
Integration Lead / Architect review: runtime log level ("Info", no "Debug" in PRD - 4.12.1),
transport path (CTS+/TMS - 6), architect approvals for custom adapters, standard-content changes
and extensions (2.6.4, 4.1), business vs technical value mapping ownership (4.5.1), choice of
mapping technique and integration pattern (4.5, 4.15), Cloud Connector path whitelisting (3.2),
and the API Management guidelines (section 5), which apply to API proxies rather than iFlows.

## How it works

```
ArchiveLoader  ->  IFlowParser (XXE-safe DOM)  ->  IFlowArtifact model  ->  rules  ->  Text / HTML / CSV / JSON
```

* `io/ArchiveLoader` - detects single iFlow / package export / container ZIPs, decodes `resources.cnt`, zip-bomb limits
* `io/IFlowParser` - BPMN2 participants, message flows (adapters), processes, exception subprocesses, sequence flows, diagram bounds
* `rules/*Rules` - one class per guideline area; add a rule by appending a `rule(...)` lambda to a group
* `GuidelineChecker` - library entry point (can be called from other Java applications or a CI job)

The parser and rules were validated against the 390 iFlows / 86 packages in SAP's public
[Integration Recipes](https://github.com/SAP/apibusinesshub-integration-recipes) repository (all load and parse).

## Releasing

Releases are built by GitHub Actions. Open **Actions → Release → Run workflow**, enter the version
(e.g. `1.0.1`) and run it: the workflow builds and tests the jar, creates the `v<version>` tag and
publishes a GitHub release with `cpi-rule-checker.jar` and the standalone zips attached. Release notes are taken from
`.github/release-notes/v<version>.md` when that file exists. Pushing a `v*` tag does the same.
