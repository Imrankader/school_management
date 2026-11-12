#!/bin/bash
# Local rehearsal: clone the dev databases (container school-postgres), mask all six, report. Touches no Neon/production.
# usage: make_masked_clones.sh <suffix>      -> databases sms_<module>_<suffix>
set -eu
SUFFIX="${1:?usage: make_masked_clones.sh <suffix>}"
HERE="$(cd "$(dirname "$0")" && pwd)"; SQL="$HERE/../sql"
MODS="auth student academic attendance fee notification"
PG() { docker exec -i school-postgres psql -U postgres -v ON_ERROR_STOP=1 "$@"; }
PG -q -d postgres -c "drop database if exists sms_hash_tmp" -c "create database sms_hash_tmp" >/dev/null
HASH=$(PG -d sms_hash_tmp -Atq -c "create extension pgcrypto" -c "select crypt(encode(gen_random_bytes(24),'hex'), gen_salt('bf',10))" | tail -1)
PG -q -d postgres -c "drop database sms_hash_tmp" >/dev/null
for m in $MODS; do
  PG -q -d postgres -c "drop database if exists sms_${m}_${SUFFIX}" -c "create database sms_${m}_${SUFFIX} template sms_${m}_db" >/dev/null
  PG -d "sms_${m}_${SUFFIX}" -v staging_hash="$HASH" < "$SQL/mask_$m.sql" 2>&1 | grep -E "MASK_OK|ERROR|ASSERT|SWEEP|COVERAGE" || { echo "mask $m produced no MASK_OK"; exit 1; }
done
