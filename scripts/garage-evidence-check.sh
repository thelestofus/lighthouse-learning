#!/usr/bin/env bash
set -uo pipefail

service="$(cd "$(dirname "$0")/.." && pwd)"
local_dir="$(cd "$service/../../local" && pwd)"
set -a
. "$local_dir/.env"
set +a

port="${LEARNING_CHECK_PORT:-18091}"
base="http://127.0.0.1:$port/api/learning"
garage="http://127.0.0.1:3900/lighthouse-files"
work="$(mktemp -d)"
failed=0
app_pid=""
compose=(docker compose -f "$local_dir/compose.yaml" --env-file "$local_dir/.env")

employee_id="00000000-0000-0000-0000-00000000c0e1"
manager_id="00000000-0000-0000-0000-00000000c0a1"
outsider_id="00000000-0000-0000-0000-00000000c0a2"
training_id="00000000-0000-0000-0000-00000000c0b2"

report() {
  if [ "$2" = "ok" ]; then echo "OK   $1"; else echo "FAIL $1"; failed=1; fi
}

psql_admin() {
  "${compose[@]}" exec -T postgres psql -U farol -d lighthouse -tA -c "$1"
}

s3() {
  curl -s --aws-sigv4 "aws:amz:garage:s3" --user "$LIGHTHOUSE_S3_LEARNING_ACCESS_KEY_ID:$LIGHTHOUSE_S3_LEARNING_SECRET_ACCESS_KEY" "$@"
}

object_keys() {
  s3 "$garage?list-type=2&prefix=certifications/" | grep -o '<Key>[^<]*</Key>' | sed 's/<[^>]*>//g' | sort
}

email_of() {
  "$local_dir/token" "$1" | python3 -I -c 'import sys,json,base64; t=sys.stdin.read().strip().split(".")[1]; t+="="*(-len(t)%4); print(json.loads(base64.urlsafe_b64decode(t))["email"])'
}

cleanup() {
  [ -n "$app_pid" ] && kill "$app_pid" 2>/dev/null && wait "$app_pid" 2>/dev/null
  for key in $(object_keys); do
    if psql_admin "select 1 from learning.certification where evidence_object_key = '$key' and person_id = '$employee_id'" | grep -q 1; then
      s3 -X DELETE "$garage/$key" >/dev/null
    fi
  done
  psql_admin "delete from learning.certification where person_id = '$employee_id'; delete from learning.person_directory where person_id in ('$employee_id','$manager_id','$outsider_id','$training_id')" >/dev/null 2>&1
  rm -rf "$work"
}
trap cleanup EXIT

jar="$(ls "$service"/target/lighthouse-learning-*.jar | grep -v original | head -1)"
[ -n "$jar" ] || { echo "FAIL no jar, run mvn package first"; exit 1; }

LEARNING_DB_URL="jdbc:postgresql://127.0.0.1:${FAROL_POSTGRES_PORT:-5432}/lighthouse" \
LEARNING_DB_PASSWORD="$LIGHTHOUSE_LEARNING_DB_PASSWORD" \
LEARNING_RABBITMQ_HOST=127.0.0.1 \
LEARNING_RABBITMQ_PASSWORD="$LIGHTHOUSE_RABBITMQ_LEARNING_PASSWORD" \
LEARNING_S3_ACCESS_KEY_ID="$LIGHTHOUSE_S3_LEARNING_ACCESS_KEY_ID" \
LEARNING_S3_SECRET_ACCESS_KEY="$LIGHTHOUSE_S3_LEARNING_SECRET_ACCESS_KEY" \
java -jar "$jar" --server.port="$port" >"$work/app.log" 2>&1 &
app_pid=$!

ready="no"
for _ in $(seq 1 90); do
  if curl -sf "http://127.0.0.1:$port/actuator/health" >/dev/null 2>&1; then ready="ok"; break; fi
  kill -0 "$app_pid" 2>/dev/null || break
  sleep 1
done
report "learning service started" "$ready"
[ "$ready" = "ok" ] || exit 1

employee_email="$(email_of adriana.esteves)"
manager_email="$(email_of adriana.ramos)"
training_email="$(email_of pedro.almeida.training)"
run_id="00000000-0000-0000-0000-00000000c0ff"
psql_admin "insert into learning.person_directory (person_id, email_key, display_name, active, primary_bu, manager_person_id, run_id, updated_at) values
  ('$employee_id','$employee_email','Check Employee',true,'BU1','$outsider_id','$run_id',now()),
  ('$outsider_id','owner.manager@example.invalid','Check Owner Manager',true,'BU1',null,'$run_id',now()),
  ('$manager_id','$manager_email','Check Unrelated Manager',true,'BU1',null,'$run_id',now()),
  ('$training_id','$training_email','Check Training',true,'BU1',null,'$run_id',now())" >/dev/null
tokens_ok="ok"
employee_token="$("$local_dir/token" adriana.esteves)" || tokens_ok="fail"
manager_token="$("$local_dir/token" adriana.ramos)" || tokens_ok="fail"
training_token="$("$local_dir/token" pedro.almeida.training)" || tokens_ok="fail"
report "tokens issued" "$tokens_ok"

head -c 300000 /dev/urandom > "$work/evidence.bin"
printf '%%PDF-1.7\n' | cat - "$work/evidence.bin" > "$work/evidence.pdf"

before="$(object_keys | wc -l | tr -d ' ')"
curl -s -o "$work/created.json" -w '%{http_code}' -H "Authorization: Bearer $employee_token" \
  -F name="Check Certificate" -F issuer="Example Institute" -F obtainedDate=2026-01-10 -F expirationDate=2027-12-31 \
  -F roleRelevant=true -F "evidence=@$work/evidence.pdf;filename=check evidence.pdf;type=text/html" \
  "$base/certifications" > "$work/upload.status"
cert_id="$(python3 -I -c 'import json,sys; print(json.load(open(sys.argv[1])).get("id",""))' "$work/created.json")"
after="$(object_keys | wc -l | tr -d ' ')"
upload="fail"
[ "$(cat "$work/upload.status")" = "201" ] && [ -n "$cert_id" ] && [ "$after" -eq $((before + 1)) ] && upload="ok"
report "upload stored one object in Garage (status $(cat "$work/upload.status"), objects $before -> $after)" "$upload"

download="fail"
status="$(curl -s -o "$work/downloaded.pdf" -w '%{http_code}' -H "Authorization: Bearer $employee_token" "$base/certifications/$cert_id/evidence")"
[ "$status" = "200" ] && cmp -s "$work/evidence.pdf" "$work/downloaded.pdf" && download="ok"
report "download returns identical bytes ($(wc -c < "$work/evidence.pdf" | tr -d ' ') bytes, status $status)" "$download"

training_status="$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $training_token" "$base/certifications/$cert_id/evidence")"
[ "$training_status" = "200" ] && report "training can read the evidence" ok || report "training can read the evidence (status $training_status)" fail

rows_before="$(psql_admin "select count(*) from learning.certification where person_id = '$employee_id'")"
objects_before="$(object_keys | wc -l | tr -d ' ')"
head -c 4000000 /dev/urandom > "$work/big.bin"
printf '%%PDF-1.7\n' | cat - "$work/big.bin" > "$work/big.pdf"
curl -s -o /dev/null -m 2 --limit-rate 200k -H "Authorization: Bearer $employee_token" \
  -F name="Interrupted" -F issuer="Example Institute" -F obtainedDate=2026-01-10 -F expirationDate=2027-12-31 \
  -F roleRelevant=true -F "evidence=@$work/big.pdf" "$base/certifications"
sleep 2
rows_after="$(psql_admin "select count(*) from learning.certification where person_id = '$employee_id'")"
objects_after="$(object_keys | wc -l | tr -d ' ')"
interrupted="fail"
[ "$rows_before" = "$rows_after" ] && [ "$objects_before" = "$objects_after" ] && interrupted="ok"
report "interrupted upload leaves no row and no object (rows $rows_before -> $rows_after, objects $objects_before -> $objects_after)" "$interrupted"

outsider_status="$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $manager_token" "$base/certifications/$cert_id/evidence")"
[ "$outsider_status" = "404" ] && report "manager outside the owner's line gets 404" ok || report "manager outside the owner's line gets 404 (status $outsider_status)" fail

exit "$failed"
