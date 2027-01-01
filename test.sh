#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
if command -v javac >/dev/null 2>&1; then javac_cmd=(javac); else javac_cmd=(java -m jdk.compiler/com.sun.tools.javac.Main); fi
"${javac_cmd[@]}" -encoding UTF-8 -d "$out" app/src/main/java/cz/mysync/app/{Fit,SyncRules,VerifyRules,LinkRules,AuditRules,FitExplorer,FitProfile,NetworkRules,PrivacyRules,ExportLimits,BatchProgress,FitIdentity,ActivityFilters,HistoryRules,CadenceLock}.java tests/Regression.java tests/FitExplorerTest.java tests/SecurityTest.java tests/BatchTest.java tests/HistoryFiltersTest.java tests/CadenceLockTest.java
java -cp "$out" cz.mysync.app.Regression "${@:1:2}"
java -cp "$out" cz.mysync.app.FitExplorerTest "$@"
java -cp "$out" cz.mysync.app.SecurityTest
java -cp "$out" cz.mysync.app.BatchTest
java -cp "$out" cz.mysync.app.HistoryFiltersTest
java -cp "$out" cz.mysync.app.CadenceLockTest
