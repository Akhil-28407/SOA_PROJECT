# Contributing to CivicVote

This file is our team's working agreement for code management.

## 1. Team responsibilities

Fill in each member's name and GitHub handle. Every module has one **owner** who designs and implements it, and a **reviewer** who must approve its pull requests.

| Module | Owner | Reviewer | Main responsibilities |
|---|---|---|---|
| `eureka-server`, `api-gateway` | _Member A (@handle)_ | _Member B_ | Service discovery, routing, edge JWT validation, CORS, correlation IDs |
| `auth-service` | _Member B (@handle)_ | _Member C_ | Registration, login, JWT issuing, user management, bootstrap admin |
| `election-service` | _Member C (@handle)_ | _Member D_ | Elections and candidates CRUD, validation, optimistic locking |
| `voting-service` | _Member D (@handle)_ | _Member A_ | Vote casting, Feign + circuit breakers, hash-chain audit ledger |
| `result-service` + frontend | _Member A/B (@handle)_ | _Member C_ | Atomic tallying, result visibility rules, UI |
| Docs, `demo.sh`, CI | everyone | — | Keep docs and the demo in sync with the code |

## 2. Branching strategy

```
main        ← always deployable; protected; only merged from develop via PR
 └─ develop ← integration branch; protected; merged from feature branches via PR
     ├─ feature/auth-user-management
     ├─ feature/voting-hash-chain
     └─ fix/result-concurrent-tally
```

1. Create an issue for the task (use the **Task** template) and assign it.
2. Branch from `develop`: `git switch develop && git pull && git switch -c feature/<service>-<topic>`
3. Commit small, focused changes (see the convention below).
4. Before opening the PR: `git fetch origin && git rebase origin/develop`. Resolve any conflicts **locally**, then run `mvn verify` again.
5. Open a PR into `develop` using the template. CI must be green and one reviewer must approve.
6. Use **squash merge** for feature branches. Delete the branch after merging.
7. At each review milestone, open a PR from `develop` into `main` and tag it: `git tag -a review-1 -m "Review 1"`.

### Resolving a merge conflict
```bash
git fetch origin
git rebase origin/develop          # conflicts are reported file by file
# edit the files and keep the correct version of each conflicted block
git add <file> && git rebase --continue
mvn -B verify                      # make sure everything still builds and passes
git push --force-with-lease
```

## 3. Commit message convention (Conventional Commits)

```
<type>(<service>): <imperative summary, max 72 chars>

feat(voting): add SHA-256 hash chain to votes
fix(result): make tally increment atomic with upsert
test(election): cover PATCH and optimistic locking
docs(review-1): explain rubric implementation
```
Types: `feat`, `fix`, `refactor`, `test`, `docs`, `chore`, `ci`.

## 4. Definition of done
- Code builds and `mvn verify` passes for every module you touched (CI enforces this)
- New endpoints return the standard `ApiResponse` envelope and the correct status codes
- Business rules have unit tests; secured endpoints have 401/403 tests
- No build output (`target/`), logs, PIDs or secrets are committed

## 5. Recommended GitHub settings (repository owner)
- **Settings → Branches → Add rule** for `main` and `develop`: require a pull request, 1 approval, and the `CI` status check to pass.
- **Settings → General → Pull Requests**: allow squash merging and automatically delete head branches.
