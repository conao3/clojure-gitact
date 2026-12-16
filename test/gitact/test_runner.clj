(ns gitact.test-runner
  (:require
   [clojure.test :as test]
   [gitact.primitive-test]))

(defn -main [& _args]
  (let [{:keys [fail error]} (test/run-tests 'gitact.primitive-test)]
    (shutdown-agents)
    (when (pos? (+ fail error))
      (System/exit 1))))
