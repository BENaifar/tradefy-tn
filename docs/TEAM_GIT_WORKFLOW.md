# Team Git workflow - working from the integrated version

The integrated version of Tradefy (Learning in English, Coach IA, CO-OP / Trading Arena, Markets,
Portfolio & Trading, Actuarial, unified admin back-office) is the **common base** for everyone:

| Part | Branch |
|---|---|
| Backend (Spring Boot) | `feature/integration-trading-back` |
| Frontend (Angular) | `feature/integration-trading-front` |

Both branches live in the same GitHub repository (`tradefy-tn`). The backend and frontend branches
have separate histories: clone the repository twice, one folder per part.

**Rules**

* `main` is never modified: no commit, merge or push to `main`.
* The old branches (`Trading-academy-*`, `market-portfolio*`, `trading-simulation`, `front`) are kept
  as they are, with their history. Do not delete or overwrite them.
* No `git push --force`, no `git reset --hard` on a shared branch, no history rewriting.
* Do not push directly to the two integration branches: work on your own branch and open a pull
  request towards the integration branch; the integration owner reviews and merges.

## 1. Get the integrated version

```bash
# Backend
git clone https://github.com/BENaifar/tradefy-tn.git tradefy-back
cd tradefy-back
git switch feature/integration-trading-back

# Frontend (in another folder)
git clone https://github.com/BENaifar/tradefy-tn.git tradefy-front
cd tradefy-front
git switch feature/integration-trading-front
```

Already have a clone? Fetch the branch and switch to it (your local work is not touched):

```bash
git fetch origin feature/integration-trading-back:refs/remotes/origin/feature/integration-trading-back
git switch feature/integration-trading-back
```

Then follow `README.md` to install and run.

## 2. Create your working branch

Name: `feature/<module>-<topic>` (e.g. `feature/actuarial-ml-service`, `feature/markets-alerts`).

```bash
git switch feature/integration-trading-back          # or ...-front
git pull --ff-only                                   # be up to date
git switch -c feature/<module>-<topic>
# ... work, then:
git add <files>
git commit -m "feat(<module>): <what and why>"
git push -u origin feature/<module>-<topic>          # your own branch only
```

Open a pull request **from your branch to `feature/integration-trading-back` (or `-front`)**.

## 3. Stay up to date

```bash
git fetch origin
git switch feature/<module>-<topic>
git merge origin/feature/integration-trading-back    # or ...-front; resolve conflicts if any
```

## 4. Bring work done on your old branch

Your old branch and the integration branch have **no common history**: `git merge` refuses
("unrelated histories") and forcing it creates conflicts on every file. Do not merge. Instead,
take only the commits made **after** your code was integrated:

```bash
git fetch origin <your-old-branch>:refs/remotes/origin/<your-old-branch>
git log --oneline origin/<your-old-branch>           # find the new commits
git switch feature/<module>-<topic>                  # your branch created from the integration branch
git cherry-pick <commit-id>                          # one commit at a time; fix conflicts, then
git cherry-pick --continue
```

Or copy the changed files by hand if the paths differ.

**What changed in the integrated version, to keep in mind when re-applying old work**

* Learning, Actuarial and admin texts are now in **English** (JSON keys, enums, routes and API paths
  are unchanged).
* Actuarial frontend: routes are under `/dashboard/actuarial/...` (`/actuarial` redirects); the API
  base comes from `environment.apiUrl`; colours follow the Tradefy black theme.
* Actuarial backend: the `OpenApiConfig` and `SecurityConfig` of the integrated project are used (the
  module's own copies were not imported); messages and number formats are in English (`Locale.US`).
* Admin back-office: one sidebar grouped by module (Overview, Trading Academy, Markets & Portfolios,
  Actuarial Management, System & Users). Market Data and Portfolios keep their own components.
* Database: new tables must come with an additive SQL script in `docs/migrations/` (see its README).
