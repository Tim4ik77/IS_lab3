#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."

api="http://127.0.0.1:${SERVER_PORT:-8080}/api"
runtime=${LAB3_RUNTIME:-"$HOME/.local/share/tickets-lab3"}
admin="admin:${ADMIN_PASSWORD:-admin-lab2}"
owner="user:${USER_PASSWORD:-user-lab2}"
other="user2:${USER2_PASSWORD:-user2-lab2}"
lab=./scripts/lab3
dir=$(mktemp -d)
run="demo-$(basename "$dir" | tr -cd '[:alnum:]')"
restore=""
trap 'if [[ -n "$restore" ]]; then "$lab" start "$restore" >/dev/null || true; fi; rm -f "$dir/"*.json "$dir/"*.body "$dir/"*.code; rmdir "$dir"' EXIT

make_file() {
    python3 - "$dir/$1.json" "$run-$1" <<'PY'
import json
import sys
from pathlib import Path

path, name = sys.argv[1:]
rows = json.loads(Path("frontend/public/import-example.json").read_text())
rows[0]["name"] = rows[0]["event"]["name"] = rows[0]["venue"]["name"] = name
Path(path).write_text(json.dumps(rows, ensure_ascii=False), encoding="utf-8")
PY
}

post() {
    local name=$1 credentials=$2
    shift 2
    curl -sS --max-time 55 -u "$credentials" -F "file=@$dir/$name.json;filename=$run-$name.json" \
        "$@" "$api/imports" -o "$dir/$name.body" -w '%{http_code}' >"$dir/$name.code"
}

expect_code() {
    if [[ $(cat "$dir/$1.code") != "$2" ]]; then
        echo "Expected HTTP $2 for $1, got $(cat "$dir/$1.code")" >&2
        cat "$dir/$1.body" >&2
        exit 1
    fi
}

query() { "$lab" psql -Atc "$1"; }
state() { query "SELECT status FROM import_operation WHERE filename = '$run-$1.json'"; }
key() { query "SELECT object_key FROM import_operation WHERE filename = '$run-$1.json'"; }
object_exists() {
    local listing
    listing=$("$lab" objects) || { echo 'S3 list failed' >&2; exit 1; }
    [[ "$listing" == *'<ListBucketResult'* ]] || { echo 'Invalid S3 list response' >&2; exit 1; }
    [[ "$listing" == *"<Key>$1</Key>"* ]]
}

domain_counts() {
    query "SELECT (SELECT count(*) FROM ticket), (SELECT count(*) FROM event),
        (SELECT count(*) FROM venue), (SELECT count(*) FROM coordinates),
        (SELECT count(*) FROM person), (SELECT count(*) FROM location)"
}

for case_name in success runtime s3-down db-down; do make_file "$case_name"; done

post success "$owner"
expect_code success 201
id=$(query "SELECT id FROM import_operation WHERE filename = '$run-success.json'")
[[ $(state success) == SUCCESS ]]
object_exists "$(key success)"
curl -fsS -u "$owner" "$api/imports/$id/file" -o "$dir/download.json"
cmp "$dir/success.json" "$dir/download.json"
curl -fsS -u "$admin" "$api/imports/$id/file" -o "$dir/download.json"
cmp "$dir/success.json" "$dir/download.json"
[[ $(curl -sS -u "$other" -o /dev/null -w '%{http_code}' "$api/imports/$id/file") == 404 ]]
echo 'Success, original file and download authorization verified.'
before_failure=$(domain_counts)

post runtime "$admin" -H 'X-Import-Demo: fail-after-put'
expect_code runtime 500
[[ $(state runtime) == FAILED ]]
[[ $(domain_counts) == "$before_failure" ]]
! object_exists "$(key runtime)" || exit 1
echo 'RuntimeException after PUT rolled back inserts and removed the file.'

restore=s3
"$lab" stop s3
post s3-down "$admin"
expect_code s3-down 503
[[ $(state s3-down) == FAILED ]]
[[ $(domain_counts) == "$before_failure" ]]
"$lab" start s3
restore=""
! object_exists "$(key s3-down)" || exit 1
echo 'S3 outage rolled back inserts and left no file.'

first_line=$(( $(wc -l <"$runtime/app.log") + 1 ))
post db-down "$admin" -H 'X-Import-Demo: pause-after-put' &
request=$!
for ((attempt=0; attempt<180; attempt++)); do
    if tail -n "+$first_line" "$runtime/app.log" | grep -q 'S3 PUT completed.*pausing'; then break; fi
    sleep .2
done
if ((attempt == 180)); then
    echo 'Expected pause after PUT. Check IMPORT_DEMO_FAULTS and app.log.' >&2
    if [[ -s "$dir/db-down.code" ]]; then cat "$dir/db-down.code" "$dir/db-down.body" >&2; fi
    exit 1
fi
db_key=$(key db-down)
object_exists "$db_key"
restore=pg
"$lab" stop pg
wait "$request"
expect_code db-down 503
object_exists "$db_key"
"$lab" start pg
restore=""
[[ $(domain_counts) == "$before_failure" ]]

for ((attempt=0; attempt<90; attempt++)); do
    if [[ $(state db-down) == FAILED ]] && ! object_exists "$db_key"; then break; fi
    sleep 2
done
if ((attempt == 90)); then
    echo 'Recovery did not finish in 180 seconds.' >&2
    exit 1
fi
object_exists "$(key success)"
echo 'PostgreSQL outage after PUT rolled back inserts and recovery removed the file.'
