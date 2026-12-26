# Stage 1 audit

Full coverage includes both production files, both test files and the imported Merr lint hook listed in audit.json. The four public production vars in api-surface.before.txt come from ns-publics and :arglists metadata.

Ten fresh JVM runs passed all 36 assertions across five tests each. Median wall time was 3.693 s, range 2.897 to 5.939 s. No flakes observed. The VM uses the workflow CLI version with the declared Maven artifacts prefetched via curl from Central and Clojars.

## T1. Duplicate tracked paths escape the uniqueness check

In test/gitact/primitive_test.clj lines 103-108, set conversion discards multiplicity. The combined result uses the same tracked vector as its expected prefix. A duplicate already present in both results passes both checks. The test still detects a second copy of restored.txt introduced only when merging untracked files.

The following mutation passes changed-files-test with no assertion failures. Run the form with `clojure -Sdeps '{:paths ["src" "test"]}' -M -e` and the entire form as one argument.

```clojure
(require '[gitact.primitive :as p] '[gitact.primitive-test :as t])
(let [original p/get-changed-files]
  (with-redefs [p/get-changed-files
                (fn [rev & [opts]]
                  (let [v (original rev (or opts {}))]
                    (if (seq v) (into [(first v)] v) v)))]
    (clojure.test/test-vars [#'t/changed-files-test])))
(shutdown-agents)
```

For independent review, check the tracked count against the set count. Production applies distinct to the combined paths. The finding concerns test coverage only.

## Other checks

Every test has falsifiable assertions. Fixture helpers isolate Git configuration and clean up repositories. The command wrapper preserves failure details. The one-argument API supplies defaults. The whitespace and picomatch comments explain edge cases. The hello entry point is referenced by build.edn. No redundant wrappers, comments repeating code, dead legacy paths, duplicate logic, fixed sleeps or confirmed production bugs found. No deletion proposed.
