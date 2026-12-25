<p align="center"><img src="docs/assets/banner.png" alt="gitact: A Clojure library for finding changed Git files and matching paths with globs" width="880"></p>

<p align="center"><strong>A Clojure library for finding changed Git files and matching paths with globs</strong></p>

<p align="center"><a href="LICENSE"><img src="https://img.shields.io/github/license/conao3/clojure-gitact" alt="License"></a> <a href="https://github.com/conao3/clojure-gitact/stargazers"><img src="https://img.shields.io/github/stars/conao3/clojure-gitact?style=flat" alt="GitHub stars"></a></p>

<p align="center"><a href="#installation">Installation</a> | <a href="#usage">Usage</a> | <a href="#development">Development</a> | <a href="#license">License</a></p>

<h1>gitact</h1>

A Clojure library providing Git utility functions for detecting changed files and matching file paths with glob patterns.

## Installation

Add the following dependency to your `deps.edn`:

```clojure
com.github.conao3/gitact {:mvn/version "0.1.XXX"}
```

Or with a Git dependency:

```clojure
com.github.conao3/gitact {:git/url "https://github.com/conao3/clojure-gitact"
                          :git/sha "XXXXXXX"}
```

## Usage

### Getting changed files

Compare the current working tree against a Git revision such as a branch, tag, or commit:

```clojure
(require '[gitact.primitive :as gitact])

(gitact/get-changed-files "main")
;; => ["src/core.clj" "test/core_test.clj"]
```

The result is a vector of unique paths relative to the repository root, with tracked changes first and non-ignored untracked files after them. Tracked paths can include deletions. A renamed file contributes both its old and new paths, regardless of the `diff.renames` setting. Paths are decoded as UTF-8 without Git quoting, so whitespace and line breaks in filenames are preserved. A clean checkout returns an empty vector.

The optional second argument lets you select another checkout (or a directory inside it) and exclude untracked files:

```clojure
(gitact/get-changed-files "HEAD" {:dir "/path/to/checkout/src"
                                 :include-untracked? false})
;; => ["src/core.clj"]
```

If Git cannot run or rejects the revision, the function returns a `merr.core/MerrError` rather than a vector. Use `merr.core/error?` to check the result and `merr.core/data` for any available command, exit status, and stderr.

### Matching paths with globs

Match file paths against glob patterns:

```clojure
(require '[gitact.primitive :as gitact])

;; Simple extension matching
(gitact/glob-match? "*.js" "app.js")      ;; => true
(gitact/glob-match? "*.js" "style.css")   ;; => false

;; Recursive matching with **
(gitact/glob-match? "**/*.md" "docs/guide/intro.md")  ;; => true
(gitact/glob-match? "src/**/*.clj" "src/app/core.clj") ;; => true
```

Globs use JVM filesystem rules, not Git pathspecs or shell expansion. For example, `src/**/*.clj` matches `src/app/core.clj` but not `src/core.clj`; use `src/{*.clj,**/*.clj}` to match both.

## Requirements

- Clojure 1.11.3 or later (this project uses 1.12.8)
- Git on `PATH` with support for `git diff --end-of-options`

## Development

Run `clojure -M:test` from the repository root. Tests use temporary local Git repositories and don't contact any remotes.

## License

Copyright 2024 conao3

Licensed under the Apache License, Version 2.0. See [LICENSE](LICENSE) for details.
