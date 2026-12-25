(ns gitact.primitive
  (:require
   [clojure.java.shell :as shell]
   [clojure.string :as string]
   [merr.core :as merr])
  (:import
   [java.io IOException]
   [java.nio.file FileSystems]))

(defn merr-invoke-command
  "Runs a command via clojure.java.shell/sh, returning its result on success
   or a MerrError on a nonzero exit or launch failure."
  [& args]
  (let [command (vec (take-while string? args))]
    (try
      (let [{:keys [exit err] :as result} (apply shell/sh args)]
        (if (zero? exit)
          result
          (merr/error {:message "Command exited unsuccessfully"
                       :data {:command command :exit exit :err err}})))
      (catch IOException e
        (merr/error {:message "Could not start command"
                     :data {:command command}
                     :cause e})))))

(defn- split-paths [output]
  (if (empty? output)
    []
    (string/split output #"\u0000")))

(defn get-changed-files
  "Returns distinct, repository-relative paths changed against a Git revision.
   Tracks Git's diff ordering, followed by non-ignored untracked paths.
   A renamed file contributes both its old and new paths.

   :dir selects a directory in the checkout (defaults to the current directory).
   :include-untracked? defaults to true; set it to false for the Git diff alone.
   Returns a MerrError if the revision is missing/invalid or Git fails."
  ([revision]
   (get-changed-files revision {}))
  ([revision {:keys [dir include-untracked?] :or {include-untracked? true}}]
   (if (and (string? revision) (not (string/blank? revision)))
     (merr/let error [root (merr-invoke-command "git" "rev-parse" "--show-toplevel"
                                                :dir (or dir shell/*sh-dir*))
                      root-dir (string/replace (:out root) #"\n\z" "")
                      tracked (merr-invoke-command "git" "--no-pager" "diff"
                                                   "--name-only" "-z" "--no-relative"
                                                   "--no-renames"
                                                   "--no-ext-diff" "--no-textconv"
                                                   "--end-of-options" revision "--"
                                                   :dir root-dir)
                      untracked (when include-untracked?
                                  (merr-invoke-command "git" "ls-files" "-z"
                                                       "--others" "--exclude-standard"
                                                       :dir root-dir))]
       (or error
           (into [] (distinct)
                 (concat (split-paths (:out tracked))
                         (split-paths (:out untracked))))))
     (merr/error {:message "Expected a non-blank Git revision"}))))

(defn glob-match?
  "Uses the default filesystem's Java glob syntax to match a complete path."
  [pattern path]
  (let [filesystem (FileSystems/getDefault)
        matcher (.getPathMatcher filesystem (str "glob:" pattern))]
    (.matches matcher (.getPath filesystem path (make-array String 0)))))
