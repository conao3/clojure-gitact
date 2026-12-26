(ns gitact.primitive-test
  (:require
   [clojure.java.io :as io]
   [clojure.java.shell :as shell]
   [clojure.string :as string]
   [clojure.test :as t]
   [gitact.primitive :as sut]
   [merr.core :as merr])
  (:import
   [java.io File IOException]
   [java.nio.file Files]
   [java.nio.file.attribute FileAttribute]))

(t/deftest glob-match?-test
  (t/is (= false (sut/glob-match? "*.js" "abcd")))
  (t/is (= true (sut/glob-match? "*.js" "a.js")))
  (t/is (= false (sut/glob-match? "*.js" "a.md")))
  (t/is (= false (sut/glob-match? "*.js" "a/b.js")))

  (t/is (= true (sut/glob-match? "*.md" ".c.md"))) ; false in picomatch
  (t/is (= true (sut/glob-match? "*.md" ".md"))) ; false in picomatch

  (t/is (= false (sut/glob-match? "*.md" "a/b/c.md")))
  (t/is (= false (sut/glob-match? ".md" "a/b/c.md")))
  (t/is (= false (sut/glob-match? "a/*.md" "a/b/c.md")))

  (t/is (= true (sut/glob-match? ".*.md" ".c.md")))
  (t/is (= true (sut/glob-match? ".md" ".md")))
  (t/is (= true (sut/glob-match? "a/**/*.*" "a/b/c.js")))
  (t/is (= true (sut/glob-match? "**/*.md" "a/b/c.md")))
  (t/is (= true (sut/glob-match? "a/**/*.md" "a/b/c.md"))))

(defn- with-temp-dir [f]
  (let [root (.toFile (Files/createTempDirectory "gitact-test-" (make-array FileAttribute 0)))
        env (into {} (keep (fn [name]
                            (when-let [value (System/getenv name)]
                              [name value])))
                  ["PATH" "SystemRoot" "WINDIR" "TMP" "TEMP"])]
    (try
      (shell/with-sh-env (assoc env
                               "GIT_CONFIG_NOSYSTEM" "1"
                               "GIT_CEILING_DIRECTORIES" (.getParent root)
                               "GIT_CONFIG_GLOBAL" (str (io/file root "empty-git-config"))
                               "GIT_ALLOW_PROTOCOL" ""
                               "GIT_NO_LAZY_FETCH" "1"
                               "GIT_TERMINAL_PROMPT" "0")
        (f root))
      (finally
        (doseq [path (reverse (file-seq root))]
          (io/delete-file path))))))

(defn- git! [dir & args]
  (let [{:keys [exit out err]} (apply shell/sh "git" "-C" (str dir) args)]
    (when-not (zero? exit)
      (throw (ex-info "Fixture Git command failed" {:args args :exit exit :err err})))
    out))

(defn- write-path! [repo path content]
  (let [file (io/file repo path)]
    (io/make-parents file)
    (spit file content)))

(defn- with-repo [f]
  (with-temp-dir
    (fn [root]
      ;; A repository directory whose name also ends in whitespace.
      (let [repo (io/file root (if (= \/ File/separatorChar) " checkout \n" "checkout"))]
        (.mkdir repo)
        (git! repo "init" "--quiet" "--template=")
        (git! repo "config" "user.name" "Gitact Fixture")
        (git! repo "config" "user.email" "fixture@example.invalid")
        (git! repo "config" "core.autocrlf" "false")
        (f repo)))))

(defn- commit! [repo message]
  (git! repo "add" "--all")
  (git! repo "commit" "--quiet" "-m" message))

(t/deftest changed-files-test
  (with-repo
    (fn [repo]
      (doseq [[path content] {".gitignore" "*.ignored\n"
                              "src/modified.clj" "old content\n"
                              "removed.txt" "file to remove\n"
                              "restored.txt" "file to restore\n"}]
        (write-path! repo path content))
      (commit! repo "Initial tree")
      (t/testing "A clean checkout returns an empty vector"
        (t/is (= [] (sut/get-changed-files "HEAD" {:dir repo}))))

      (let [staged (if (= \/ File/separatorChar) " 新規\tfile\n.clj " "新規 file.clj")
            untracked (if (= \/ File/separatorChar) "new file\n" "new file")]
        (write-path! repo staged "staged content\n")
        (git! repo "add" "--" staged)
        (write-path! repo "src/modified.clj" "modified in the working tree\n")
        (io/delete-file (io/file repo "removed.txt"))
        (git! repo "rm" "--quiet" "--cached" "--" "restored.txt")
        (write-path! repo untracked "untracked content\n")
        (write-path! repo "ignored.ignored" "ignored content\n")

        (let [tracked (sut/get-changed-files "HEAD" {:dir repo :include-untracked? false})
              all (sut/get-changed-files "HEAD" {:dir repo})]
          (t/testing "Tracked paths preserve whitespace, Unicode, and line breaks"
            (t/is (vector? tracked))
            (t/is (= (count tracked) (count (set tracked))))
            (t/is (= #{staged "src/modified.clj" "removed.txt" "restored.txt"}
                     (set tracked))))
          (t/testing "Only non-ignored untracked paths are appended, with no duplicates"
            (t/is (= (conj tracked untracked) all)))
          (t/testing "Paths are relative to the root even from a subdirectory"
            (git! repo "config" "diff.relative" "true")
            (t/is (= all (sut/get-changed-files "HEAD" {:dir (io/file repo "src")})))
            (shell/with-sh-dir (io/file repo "src")
              (t/is (= all (sut/get-changed-files "HEAD"))))))))))

(t/deftest changed-files-rename-test
  (with-repo
    (fn [repo]
      (write-path! repo "src/old.clj" "first line\nsecond line\n")
      (commit! repo "Initial tree")
      (io/make-parents (io/file repo "docs/new.clj"))
      (git! repo "mv" "src/old.clj" "docs/new.clj")
      (doseq [renames ["true" "copies" "false"]]
        (t/testing (str "A rename lists both paths with diff.renames=" renames)
          (git! repo "config" "diff.renames" renames)
          (t/is (= ["docs/new.clj" "src/old.clj"]
                   (sut/get-changed-files "HEAD" {:dir repo}))))))))

(t/deftest changed-files-revision-test
  (with-repo
    (fn [repo]
      (write-path! repo "start.txt" "initial content\n")
      (commit! repo "Initial tree")
      (write-path! repo "committed.txt" "another commit\n")
      (commit! repo "Second tree")
      (write-path! repo "untracked.txt" "outside the commit range\n")

      (t/testing "Existing git diff revision ranges still work"
        (t/is (= ["committed.txt"]
                 (sut/get-changed-files "HEAD~1..HEAD"
                                        {:dir (str repo) :include-untracked? false}))))

      (t/testing "Git failures include the exit status and stderr"
        (let [result (sut/get-changed-files "missing-revision" {:dir repo})
              {:keys [command exit err]} (merr/data result)]
          (t/is (merr/error? result))
          (t/is (and (integer? exit) (not (zero? exit))))
          (t/is (not (string/blank? err)))
          (t/is (= ["missing-revision" "--"] (take-last 2 command)))))))

  (t/testing "A missing or blank revision returns an error value"
    (doseq [revision [nil "" "  "]]
      (t/is (merr/error? (sut/get-changed-files revision)))))

  (t/testing "A directory outside a checkout fails before reading paths"
    (with-temp-dir
      (fn [root]
        (let [result (sut/get-changed-files "HEAD" {:dir root})]
          (t/is (merr/error? result))
          (t/is (= ["git" "rev-parse" "--show-toplevel"]
                   (:command (merr/data result)))))))))

(t/deftest invoke-command-launch-failure-test
  (let [cause (IOException. "Executable not available")]
    (with-redefs [shell/sh (fn [& _] (throw cause))]
      (let [result (sut/merr-invoke-command "git" "status" :dir "checkout")]
        (t/is (merr/error? result))
        (t/is (= {:command ["git" "status"]} (merr/data result)))
        (t/is (identical? cause (merr/cause result)))))))
