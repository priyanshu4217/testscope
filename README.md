# TestScope

Runs only the tests that a code change can affect, and says why. For Java projects built with Maven.

```
$ java -jar testscope.jar run
...
TestScope: Ran 3 of 341 test classes and skipped 338.
```

Most test runs repeat tests that a change can't break. TestScope watches which classes each test really uses, then
skips the tests whose classes haven't changed. When it isn't sure, it runs the test.

- **No changes to your project.** It works with your existing `pom.xml`, JUnit 4 or 5, and multi-module builds.
- **Every decision has a reason,** such as "uses `PaymentService` via `CheckoutService`, which changed".
- **It measures its own mistakes.** Shadow mode runs everything and reports each failure that TestScope would have missed.

**[See the demo dashboard](https://priyanshu4217.github.io/testscope/)**, with real runs on Apache Commons Lang.

## Does it work?

Measured on Apache Commons Lang, which has 341 test classes and takes about 5 minutes to test:

| | |
|---|---|
| Failures missed, in 25 real bugs from the project's history | **0** of 36 |
| Time for commits that affect up to 71 test classes | 1 min 3 s to 1 min 34 s |
| Time for a commit that affects nearly every test | 5 min 9 s, slightly slower than a full run |
| Commits that need at most 67 of the 341 test classes | 72 of the last 90 |

[How this was measured](docs/benchmarks.md)

## Use it on your computer

You need Java 17 or newer and Maven. Build the tool once:

```
cd cli
mvn package -DskipTests
```

Then, in the project you want to test:

```
java -jar testscope.jar record            # run every test and remember what each one uses
java -jar testscope.jar run               # like "mvn test", but skips tests your changes can't affect
java -jar testscope.jar explain CartTest  # why does this test run, or not?
```

Run the jar without a command to see every option. Anything after `--` goes to Maven, for example
`run -- -Pfast`. Use the same Maven arguments for `record` and `run`.

Recordings stay valid as the code changes, but more tests get selected as they age. Record again regularly, for
example every night.

## Use it on GitHub

Record on the main branch and select tests on pull requests:

```yaml
name: Tests
on:
  push: { branches: [main] }
  pull_request:
permissions:
  contents: read
  pull-requests: write # to post the result as a comment
jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with: { distribution: temurin, java-version: 21, cache: maven }
      - uses: priyanshu4217/testscope@main
        with:
          command: ${{ github.event_name == 'push' && 'record' || 'run' }}
```

Start with `shadow` in place of `run`. It skips nothing, but shows what would have been skipped and whether that
would have hidden a failure. Switch to `run` once you trust it. All settings are described in [action.yml](action.yml).

## Dashboard

The dashboard shows missed failures, time per run, flaky tests and the reason behind every decision.

```
cp .env.example .env   # then set both values
docker compose up --build
```

It opens at http://localhost:8080. To send it results from GitHub, give the action a `server-url` and a
`server-token`, or upload `.testscope/report.json` yourself:

```
curl -H "Authorization: Bearer $TESTSCOPE_TOKEN" -H "Content-Type: application/json" \
     --data-binary @.testscope/report.json http://localhost:8080/api/runs
```

Uploading needs the token, but anyone who can reach the server can read it. Put it behind a login if your class names
are private.

## How it decides

`record` runs each test class in its own JVM and reads the JVM's class-load log to see which project classes it used.
`run` compares every compiled class with the recording. Line numbers are ignored, so comments don't count.

A recorded test class runs if any of these is true:

- a class it used was changed or deleted
- it failed in the recording
- it searches the classpath (Spring component scanning, ArchUnit and similar) and any class changed

Everything runs if any of these is true:

- there is no readable recording
- the Java version, operating system or Maven arguments differ
- a file other than source code or documentation changed, such as `pom.xml`, config or test data

TestScope tells Maven which tests to **skip**, not which to run, so a test it has never seen always runs.

If a file can't affect any test, list it in `.testscopeignore`, one pattern per line, such as `scripts/**`.

## Known gaps

These changes can affect a test without being noticed. Shadow mode helps you find out whether they matter to you.

- a new version of a `-SNAPSHOT` dependency, or anything else outside the project folder
- different environment variables, databases or other services
- a new class that a test finds by name, or by searching the classpath with a library not listed in `JvmLog`
- a test that takes a different path each time, for example at random

Also good to know:

- Only tests run by `mvn test` (Surefire) are covered, not integration tests run by Failsafe.
- Tests that use Spring component scanning run after every class change in their module or one it depends on.
- Selection helps when the tests take minutes. If a project's tests take seconds, compiling dominates.

## How it's built

| Folder | What it is |
|---|---|
| [cli](cli) | The tool: Java, ASM, and a Maven extension that picks the tests just before they start |
| [server](server) | Stores results: Spring Boot and PostgreSQL |
| [dashboard](dashboard) | Shows them: React, TypeScript and Tailwind CSS |
| [action.yml](action.yml) | The GitHub Action |

```mermaid
flowchart LR
  main[Main branch] -->|record| rec[(Recording)]
  pr[Pull request] -->|compile| sel[Compare classes]
  rec --> sel
  sel -->|skip list| mvn[Maven runs the rest]
  mvn --> comment[Pull request comment]
  mvn --> server[Server] --> dash[Dashboard]
```

Checks to run before a commit:

```
cd cli && mvn verify              # about 8 minutes: also breaks a sample project in 9 ways and compares with a full run
cd server && mvn verify           # starts its own PostgreSQL
cd dashboard && npm ci && npm test && npm run build
```

## License

[MIT](LICENSE)
