#!/bin/bash
# Refuses (exit 1) if a staging env file could connect to, or share credentials with, production.
# usage: guard.sh <staging-env-file>
# Prints only STAGING values (module, endpoint id, database). Production values are compared, never printed.
set -u
STG="${1:?usage: guard.sh <staging-env-file>}"
# GUARD_PROD_FILE exists only so the guard itself can be tested against a synthetic "production" file.
PROD="${GUARD_PROD_FILE:-$(cd "$(dirname "$0")/../.." && pwd)/school-management/.env}"
fail=0
bad() { echo "GUARD FAIL: $*"; fail=1; }

[ -r "$STG" ] || { echo "GUARD FAIL: cannot read $STG"; exit 1; }
[ -r "$PROD" ] || { echo "GUARD FAIL: production reference file not found, cannot prove isolation"; exit 1; }

val() { grep -E "^$2=" "$1" | head -1 | cut -d= -f2-; }
endpoint() { sed -E 's#^jdbc:postgresql://([^/:?]+).*#\1#; s#-pooler##' | cut -d. -f1; }   # ep-xxxx (pooler or direct)
dbname()   { sed -E 's#^jdbc:postgresql://[^/]+/([^?]+).*#\1#'; }

# --- secrets must differ
[ -n "$(val "$STG" DB_PASSWORD)" ] || bad "DB_PASSWORD is empty"
[ -n "$(val "$STG" JWT_SECRET)" ]  || bad "JWT_SECRET is empty"
[ "$(val "$STG" DB_PASSWORD)" != "$(val "$PROD" DB_PASSWORD)" ] || bad "DB_PASSWORD is identical to production"
[ "$(val "$STG" JWT_SECRET)"  != "$(val "$PROD" JWT_SECRET)"  ] || bad "JWT_SECRET is identical to production"
stg_jwt="$(val "$STG" JWT_SECRET)"
[ ${#stg_jwt} -ge 48 ] || bad "JWT_SECRET shorter than 48 characters"
grep -qE '^BOOTSTRAP_' "$STG" && bad "BOOTSTRAP_* variables must not be set in staging"

# --- the six URLs: present, never a production endpoint, same SSL
prod_eps=$(for m in AUTH STUDENT ACADEMIC ATTENDANCE FEE NOTIFICATION; do val "$PROD" ${m}_DB_URL | endpoint; done | sort -u)
echo "module        endpoint (staging)            database"
for m in AUTH STUDENT ACADEMIC ATTENDANCE FEE NOTIFICATION; do
  u=$(val "$STG" ${m}_DB_URL)
  [ -n "$u" ] || { bad "${m}_DB_URL missing"; continue; }
  ep=$(echo "$u" | endpoint); db=$(echo "$u" | dbname)
  printf '%-13s %-29s %s\n' "$m" "$ep" "$db"
  echo "$u" | grep -q '<' && bad "${m}_DB_URL still contains a placeholder"
  echo "$prod_eps" | grep -qx "$ep" && bad "${m}_DB_URL points at a PRODUCTION endpoint"
  echo "$u" | grep -q 'sslmode=require' || bad "${m}_DB_URL lacks sslmode=require"
done
[ "$(for m in AUTH STUDENT ACADEMIC ATTENDANCE FEE NOTIFICATION; do val "$STG" ${m}_DB_URL | endpoint; done | sort -u | wc -l)" -le 1 ] || bad "the six URLs use different endpoints (expected one staging endpoint)"

if [ $fail -eq 0 ]; then echo "GUARD OK: no production endpoint, password or JWT secret in $(basename "$STG")"; else exit 1; fi
