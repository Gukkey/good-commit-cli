# Building and releasing good-commit

## Local build

```text
# Build the shaded jar + .exe (Maven must run on JDK 17+ because of launch4j;
# the CLI itself still compiles to Java 11)
mvn clean package

# Bump the version AND build in one step
mvn versions:set -DnewVersion=1.2.0 clean package
# -> target/good-commit-cli-1.2.0.jar  and  target/good-commit-cli.exe
```

The shaded jar is the runnable artifact. The `.exe` is produced automatically during
`package` by `launch4j-maven-plugin` (console header, requires JRE 11+ at runtime).
If a user runs the exe without Java, launch4j shows a download prompt pointing at
Adoptium (configured via `<downloadUrl>` in `pom.xml`).

## Releasing (automated)

Releases happen when a PR is merged into `main` **with one of these labels**
(add them to the PR sidebar before merging):

- `bump:major` — breaking change → e.g. `1.1.1` → `2.0.0`
- `bump:minor` — new feature → e.g. `1.1.1` → `1.2.0`
- `bump:patch` — fix → e.g. `1.1.1` → `1.1.2`

No label = no release: nothing is built or pushed.

The workflow (`.github/workflows/release.yml`, triggered via
`release-on-merge.yml` with `pull_request_target`) then:

1. Computes the next version from the label and the current `pom.xml`.
2. `mvn versions:set ... clean package` → jar + exe.
3. Creates the GitHub Release `vX.Y.Z` and uploads `good-commit-cli.exe`.
4. Runs `scripts/bump-version.ps1` → bumps `<version>` in `good-commit/good-commit.nuspec`
   and the `url` + `checksum` in `good-commit/tools/chocolateyinstall.ps1`, and updates
   `releases/good-commit-cli.json` (Scoop).
5. Commits the bump back to `main` as the GitHub Actions bot.
6. `choco pack` + `choco push` to community.chocolatey.org.

Keep the install URL versioned (`.../releases/download/vX.Y.Z/...`) so pinned installs
stay reproducible — do not switch it to `releases/latest/download/...`.

## Manual fallback

- **Actions page:** run the *Release* workflow with a version (e.g. after fixing a
  pipeline failure).
- **Tag:** pushing a `vX.Y.Z` tag triggers the same workflow.

The workflow fails early when a release tag already exists, so re-running the same
version is blocked; delete the release/tag or bump further before retrying.

## One-time setup

- Labels: `bump:major`, `bump:minor`, `bump:patch` (repo → Issues/PRs → Labels).
- Secret: `CHOCO_API_KEY` (Settings → Secrets and variables → Actions → repository secret).

## Notes

- **Chocolatey moderation:** pushed packages wait in the moderation queue before they
  are live on community.chocolatey.org (see https://ch0.co/moderation). New packages
  always go through human review; later versions are faster once trusted.
- **Java runtime:** the exe requires Java 11+ but no JRE is installed as a Chocolatey
  dependency (MSI installs need admin rights and fail on non-admin Chocolatey installs).
- **Native access warning:** the interactive model picker uses JLine; on Java 21+ this
  prints a "restricted method" warning unless native access is granted. The launch4j
  configuration already passes `--enable-native-access=ALL-UNNAMED`. For local/IDE runs
  set `JAVA_TOOL_OPTIONS=--enable-native-access=ALL-UNNAMED`.
