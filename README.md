![image](https://github.com/user-attachments/assets/0799573c-25f2-4396-9d3d-68904fd85382)

If you like this project or want this CLI to be in scoop please consider giving a ⭐.

# Good Commit CLI

`good-commit` creates git commits that follow the
[Conventional Commits](https://www.conventionalcommits.org) specification. It is the command-line
companion of the [good-commit website](../good-commit) and shares its flow:

1. commit type (`feat`, `fix`, `docs`, ...)
2. gitmoji (on by default, auto-matched to the type)
3. scope, with your previously used scopes remembered
4. short description and the breaking-change marker
5. optional body
6. footers: issue references, breaking-change details, co-authors and custom trailers
7. a lint check, an editing step, then the commit

Either answer the prompts yourself (`--manual`), or let an OpenCode model draft the message
from your staged changes and edit it before committing.

# Requirements

- Git
- Java 11 or newer to run the jar (the `.exe` releases bundle their own runtime)

# Installation

## Linux / macOS

Download the latest `good-commit-cli-<version>.jar` from the
[GitHub Releases](https://github.com/Gukkey/good-commit-cli/releases) page, then run it
with a JRE 11+:

```sh
java --enable-native-access=ALL-UNNAMED -jar good-commit-cli-<version>.jar --help
```

A convenience launcher is provided in `scripts/good-commit`. Copy it next to the jar
(named `good-commit-cli.jar`) and make it executable:

```sh
chmod +x good-commit
./good-commit --manual
```

## Windows

Download `good-commit-cli.exe` from the GitHub Releases page and run it directly — no
separate Java install is required.

# Usage

## Manual mode (no key needed)

```text
good-commit --manual
```

Some prompts can be answered ahead of time with flags; anything you pass is used as-is and
everything else is asked interactively:

```text
good-commit --manual --scope-type fix --scope api --description "handle an expired token" --no-gitmoji
```

## Automatic mode (OpenCode key)

The first time you run `good-commit` without a saved key it asks for your
[OpenCode](https://opencode.ai) API key and whether it is an OpenCode **Go** subscription key or a
**pay-as-you-go Zen** key (they use different endpoints, and the CLI verifies the key against the
plan you pick). Press Enter to skip and use the manual prompts instead.

Once a key is saved, plain `good-commit` reads your staged diff, asks the model for the commit
parts, formats them exactly like the manual flow, and then opens the result in your editor:

```text
good-commit                     # generate, edit, commit
good-commit --no-edit           # generate and commit without opening the editor
good-commit --model glm-5.3-flash   # use a different model just this once
good-commit --dry-run           # print the generated message and stop
good-commit --manual            # force the prompts
```

If your branch name contains a ticket key such as `feature/PROJ-456-login`, you will be asked
whether to add `Refs PROJ-456` to the message. Ticket keys are kept as-is (`PROJ-456`); only bare
numbers gain a `#` (`123` becomes `#123`). The model is never asked to invent ticket numbers.

### Managing the key and the model

```text
good-commit auth                # show, replace or remove the saved key
good-commit auth --plan go      # add a key for the Go plan
good-commit auth --remove       # remove the saved key
good-commit models              # pick the model from a terminal list (↑/↓ or type to filter)
good-commit models --plan zen   # list the other plan's models
```

For OpenCode Go, requests identify themselves with the client's own `User-Agent`
(`good-commit/<version>`) and a stable per-run session ID in the `x-opencode-session` header,
which Go requires for chat requests; Zen keys work with the same headers.

The default model is `deepseek-v4.1-flash` (available on both plans, a fraction of a cent per
commit on Zen). Your choice is saved and reused for every commit until you change it. If you would
rather pick a model before every commit, set `opencode.prompt-model-each-time=true` in the config
file described below.

### Steering the generated messages (instructions files)

Automatic mode sends two optional instruction files to the model as extra style guidance,
after the fixed Conventional Commits rules (which always win on conflict):

- `~/.good-commit/instructions.md` - your personal file. A starter template is created the
  first time a key is saved; edit it any time. Point `ai.instructions.file` in the config
  at a different path if you prefer.
- `.good-commit.md` at the repository root - project/team style, if you choose to commit one.

Lines starting with `#` in either file are treated as comments for you and are not sent.
Each file is capped at about 4,000 characters. For example:

    Prefer scopes from: api, auth, ui, core
    Keep bodies to at most two short sentences.
    Write the body as bullet points.
    Example we like: feat(api): add pagination to the users endpoint

## Editing the message

Unless you pass `--no-edit` (or `--safe=false`), the generated message opens in your editor.
Editors are tried in git's order (`$GIT_EDITOR`, `core.editor`, `$VISUAL`, `$EDITOR`, then
notepad on Windows or vi elsewhere); one that cannot be started (for example VS Code when only
`code.cmd` is on PATH, which is resolved automatically on Windows) falls through to the next
with a warning, and `--wait` is added automatically for VS Code when your config omits it. Emptying the file aborts the commit, just like `git commit`. After the
editor closes you confirm with `y`/`n` before anything is committed.

## Options

| Flag | Meaning |
|---|---|
| `--scope-type` | Commit type, e.g. `feat` |
| `--scope` | Scope in parentheses, e.g. `auth` |
| `--description` | Short summary of the change |
| `--commit-body` | Longer body text |
| `--breaking-changes` | Breaking-change footer text (implies the `!` marker) |
| `--breaking`, `--draw-attention` | Add the `!` breaking marker |
| `--issue-references` | e.g. `"Closes #123, PROJ-456"` (each entry becomes a footer) |
| `--safe=false` | Skip the editor and commit directly (same as `--no-edit`) |
| `--manual` | Always use the prompts |
| `--no-edit` | Do not open the editor |
| `--dry-run` | Print the message, do not commit |
| `--model` | OpenCode model for this run only |
| `--plan` | `go` or `zen` for this run |
| `--gitmoji` | A gitmoji code (`:bug:`), name (`bug`), emoji, or `none` |
| `--no-gitmoji` | No gitmoji on this commit |
| `--gitmoji-format` | `emoji` (default) or `code` |
| `--gitmoji-position` | `after-type` (default) or `before-type` |

Anything else you pass is forwarded to `git commit` as its own argument, for example
`good-commit --manual --no-verify --amend`. `-m` is rejected on purpose: good-commit builds the
message itself.

Run `good-commit --help` for the short version of this table.

# Configuration

Settings live in `~/.good-commit/config.properties`:

- `opencode.api.key`, `opencode.plan` (`go`/`zen`), `opencode.model`
- `opencode.prompt-model-each-time` (`true`/`false`)
- `ai.instructions.file` (optional path to your instructions file)
- `gitmoji.enabled`, `gitmoji.format`, `gitmoji.position`
- `cached.scopes` (comma-separated, newest first)

The `OPENCODE_API_KEY` environment variable takes precedence over the saved key when set.

> The API key is stored as plain text in that file. The CLI restricts the file to your user
> account where the filesystem allows it, but treat the file like any other credential: do not
> commit it or share it. If in doubt, use the environment variable instead.

## Privacy

In automatic mode the staged diff (excluding lock files and generated files, capped at about
12,000 characters, with likely secrets redacted) plus your branch name and recent commit subjects
are sent to OpenCode. Nothing is sent in manual mode or with `--dry-run` before a key exists.

# Local development

```text
# Build the shaded jar only
mvn clean package
java -jar target/good-commit-cli-<version>.jar --help

# Bump the version AND build the jar + .exe in one step
mvn versions:set -DnewVersion=1.2.0 clean package
# -> target/good-commit-cli-1.2.0.jar  and  target/good-commit-cli.exe
```

The shaded jar is the runnable artifact. The `.exe` is produced automatically during
`package` by `launch4j-maven-plugin` (console header, requires JRE 11+). Release `.exe`
files are that same artifact uploaded to GitHub Releases.

### Building and releasing

See [BUILDING.md](BUILDING.md) for build, .exe and Chocolatey packaging instructions.

The commit types, gitmojis and formatter in `src/main/java/com/goodcommit/constants` and
`src/main/java/com/goodcommit/commit` are ports of the website's `commitTypes.js`, `gitmojis.js`
and `commitFormatter.js`. `src/test/resources/com/goodcommit/commit/parity-cases.json` holds
expected outputs produced by the website itself, and `CommitFormatterParityTest` fails if the CLI
and the website ever disagree on a message.

# FAQ

1. Why should I use this CLI?

   Ans: Good commit CLI can help you to learn and get into
   [Conventional Commits](https://www.conventionalcommits.org), and if you want, it can draft the
   message for you from your staged changes so you only edit and confirm.

2. Using this CLI is way annoying

   Ans: If you find this CLI annoying that means you might have a gist of conventional commits by
   now. You are no longer in the need of this CLI and it has served its purpose (I hope). You can
   now create git commits following conventional commits faster by typing the commit message
   yourself. (Flags and `--no-edit` also make the automatic flow a lot less annoying.)

3. Why should I follow conventional commits?

   Ans: Anything that follows a standard or specification can be automated to an extent. For an
   instance, you can generate automated commit messages by hooks or tools, or use your favorite
   model to create commits following this standard. Also other developers can understand what your
   commit does.

4. How are .exe builds and Chocolatey releases automated?

   Ans: `launch4j-maven-plugin` builds `good-commit-cli.exe` automatically during
   `mvn clean package`, so no separate launch4j step is needed. Tagging a release
   (`vX.Y.Z`) or running the `Release` workflow triggers `.github/workflows/release.yml`,
   which builds the jar + exe, uploads the exe to the GitHub Release, bumps the
   Chocolatey/Scoop files, and packs & pushes the package to Chocolatey (requires the
   `CHOCO_API_KEY` secret). GraalVM native images are not used yet.