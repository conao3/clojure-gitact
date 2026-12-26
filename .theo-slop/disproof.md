# Independent review of 4bfd702c5db90208778c4bde4d265390d78b768f

The sole finding in audit.json survived as a test defect. No finding was disproved or vetoed. The two performance leads below are separate from that count.

## T1 survived for the mixed-file fixture

README.md promises unique paths. In test/gitact/primitive_test.clj:103-108, converting tracked to a set checks membership but loses multiplicity. The expected combined vector copies tracked, including any duplicate. Both subdirectory checks reuse the same combined result. The comparison still catches an extra restored.txt introduced only during the merge.

I ran gitact.primitive-test with Clojure 1.12.8 and OpenJDK 21 via clojure.main. All five tests and 36 assertions passed. I then rebound get-changed-files in memory, forwarding to the original two-argument implementation with options defaulting to {}. For vector results of at least N entries I prepended the first entry, leaving errors untouched.

| N | Full suite outcome |
| --- | --- |
| 1 | Four failures. Three rename cases at line 125 and the revision range at line 138 caught the duplicate. |
| 4 | All 36 assertions passed despite five tracked entries for four distinct paths and six combined entries for five paths. |

The second run isolates the gap even with the exact-vector tests active. The smallest correction is to add `(is (= (count tracked) (count (set tracked))))` using the fixture's t/is alias. This preserves flexibility in Git ordering. Production already applies distinct across both streams in src/gitact/primitive.clj.

## Supplemental performance checks

- **10wh.md survived for repeated patterns only.** I used the same A and B functions and 96 MiB heap, alternating AB and BA for four warmup and twelve measured pairs. Every pair returned identical ordered vectors of 25,000 matches from 50,000 paths. The geometric mean was 2.863x, the minimum 2.424x and the lower endpoint of the paired 95% log-ratio interval 2.682x using the Stage 1 formula. Raw pairs in disproof.json are normalized to A then B. Source, tests and README expose single-path calls only. The result supports local reuse by a batch consumer. It gives no basis for changing glob-match? or adding a global cache.
- **ci-wins.md fails the evidence threshold for adoption.** The check job lacks explicit Maven caching. The local 0.845 s staging difference excludes hosted restore/save costs, resolution and build dependencies. No hosted speedup is established. Full history serves git/commit-count in build.edn. The three action tags agree with actions.lock.

## Safeguards

Runtime ns-publics and arglists matched api-surface.before.txt for -main, merr-invoke-command, both get-changed-files arities and glob-match?. build.edn uses gitact.main, the Git calls depend on the wrapper's error handling, and README documents both revision forms and single-path matching. No export or consumer changes are proposed. No fixed or victim sleeps appeared in source or tests. The workflow timeout and concurrency cancellation remain intact.

WORKFLOW_ACTIONS_LOCK_NEEDED: no
