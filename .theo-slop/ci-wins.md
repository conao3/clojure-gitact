# CI execution time

## One opportunity for dependency caching

The check job in .github/workflows/ci.yml has no explicit Maven dependency cache. For actions/setup-java, consider `cache: maven` and `cache-dependency-path: deps.edn`. Measure cache restore and save overhead on hosted runners before adoption.

Cloud VM test dependency staging took 0.852757 s cold and 0.007643 s with local files present. The difference is **0.845114 s** of local staging time. This excludes queue time, GitHub cache transfer, Maven resolution and build-only dependencies. Net hosted savings are unknown.

The probe uses four Python worker threads, one curl -fsSL process per missing file, and perf_counter around each complete pass. It checks the same 14 paths under ~/.m2/repository twice. Central supplies the JARs and POMs for clojure 1.12.8, tools.logging 1.3.2, spec.alpha 0.5.238 and core.specs.alpha 0.4.74 plus pom.contrib POMs 1.2.0 and 1.4.5. Clojars supplies JARs and POMs for merr 1.0.203 and graal-build-time 1.0.6.

## Workflow checks

The single job runs tests, lint and one uberjar build. Full history supports the git/commit-count version in build.edn. The workflow cancels superseded runs per ref and limits execution to 15 minutes. No Nix, Cargo, forced single-job build, duplicate build or explicit tool compilation. All three uses references are release tags listed in actions.lock.

WORKFLOW_ACTIONS_LOCK_NEEDED: no
