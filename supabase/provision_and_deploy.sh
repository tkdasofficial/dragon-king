#!/usr/bin/env bash
set -euo pipefail

# Dragon King — Automated Supabase Project Discovery, Migration & Edge Function Deployment
# Uses SB_PAT from environment or hidden terminal prompt without printing, logging, or exposing in argv.

trap 'unset SUPABASE_ACCESS_TOKEN SB_PAT' EXIT

if [[ -z "${SB_PAT:-}" ]]; then
  if [[ -t 0 ]]; then
    read -rsp "Enter Supabase PAT (input hidden, not saved to disk/history): " SB_PAT
    echo ""
  fi
fi

if [[ -z "${SB_PAT:-}" ]]; then
  echo "ERROR: SB_PAT is not set in environment. Export SB_PAT (or use GitHub Actions Secrets / local hidden prompt) before running." >&2
  exit 1
fi

export SUPABASE_ACCESS_TOKEN="$SB_PAT"
API_BASE="https://api.supabase.com/v1"

sb_api_get() {
  local path="$1"
  printf 'header = "Authorization: Bearer %s"\n' "$SB_PAT" | curl -fsSL -K - "${API_BASE}${path}"
}

sb_api_get_optional() {
  local path="$1"
  printf 'header = "Authorization: Bearer %s"\n' "$SB_PAT" | curl -fsSL -K - "${API_BASE}${path}" 2>/dev/null || echo "[]"
}

echo "1. Discovering existing Supabase organization and project..."
ORGS_JSON=$(sb_api_get_optional "/organizations")
PROJECTS_JSON=$(sb_api_get "/projects")

PROJECT_INFO=$(python3 - <<'PY' "$ORGS_JSON" "$PROJECTS_JSON"
import json, sys
orgs = json.loads(sys.argv[1]) if sys.argv[1].strip().startswith("[") else []
projects = json.loads(sys.argv[2])
if not projects:
    raise SystemExit("No existing Supabase project found.")
proj = next((p for p in projects if "dragon" in (p.get("name") or "").lower()), projects[0])
org_id = proj.get("organization_id") or proj.get("organization_slug") or ""
org = next((o for o in orgs if o.get("id") == org_id), orgs[0] if orgs else None)
org_name = (org.get("name") if isinstance(org, dict) else None) or proj.get("organization_slug") or org_id or "default"
print(json.dumps({
    "org_id": org_id,
    "org_name": org_name,
    "project_ref": proj.get("id") or proj.get("ref"),
    "project_name": proj.get("name"),
    "region": proj.get("region"),
}))
PY
)

ORG_NAME=$(echo "$PROJECT_INFO" | python3 -c "import sys,json; print(json.load(sys.stdin)['org_name'])")
PROJECT_REF=$(echo "$PROJECT_INFO" | python3 -c "import sys,json; print(json.load(sys.stdin)['project_ref'])")
PROJECT_NAME=$(echo "$PROJECT_INFO" | python3 -c "import sys,json; print(json.load(sys.stdin)['project_name'])")
SUPABASE_URL="https://${PROJECT_REF}.supabase.co"

echo "Found Organization: ${ORG_NAME}"
echo "Found Project: ${PROJECT_NAME} (ref: ${PROJECT_REF})"

KEYS_JSON=$(sb_api_get "/projects/${PROJECT_REF}/api-keys")
ANON_KEY=$(python3 - <<'PY' "$KEYS_JSON"
import json, sys
keys = json.loads(sys.argv[1])
chosen = ""
for target in ("anon", "publishable"):
    for k in keys:
        name = (k.get("name") or "").lower()
        if name == target and k.get("api_key"):
            chosen = k["api_key"]
            break
    if chosen:
        break
print(chosen)
PY
)

if [[ -z "$ANON_KEY" ]]; then
  echo "ERROR: Could not retrieve anon/publishable key for project ${PROJECT_REF}." >&2
  exit 1
fi

echo "Retrieved Project URL: ${SUPABASE_URL}"

echo "2. Updating supabase/config/config.kt (app backend link; no .env required)..."
mkdir -p supabase/config
python3 - <<'PY' "$SUPABASE_URL" "$ANON_KEY"
import pathlib, re, sys
url, anon = sys.argv[1], sys.argv[2]
cfg_path = pathlib.Path("supabase/config/config.kt")
google_android_client_id = ""
google_client_id = ""
if cfg_path.exists():
    existing = cfg_path.read_text()
    m_android = re.search(r'const val GOOGLE_ANDROID_CLIENT_ID:\s*String\s*=\s*"([^"]*)"', existing)
    if m_android:
        google_android_client_id = m_android.group(1)
    m = re.search(r'const val GOOGLE_WEB_CLIENT_ID:\s*String\s*=\s*"([^"]*)"', existing)
    if m:
        google_client_id = m.group(1)

content = f"""package com.dragonking.supabase.config

/**
 * Direct Supabase backend link configuration for the Dragon King Android app.
 * Contains only public client connection values (Project URL + public anon key).
 * Never place privileged secrets (service_role, SB_PAT, DB passwords) here.
 */
object SupabaseBackendConfig {{
    const val SUPABASE_URL: String = "{url}"
    const val SUPABASE_ANON_KEY: String = "{anon}"
    const val GOOGLE_ANDROID_CLIENT_ID: String = "{google_android_client_id}"
    const val GOOGLE_WEB_CLIENT_ID: String = "{google_client_id}"
}}
"""
cfg_path.write_text(content)
PY

echo "3. Linking Supabase CLI and pushing additive SQL migrations (without resetting DB)..."
npx --yes supabase link --project-ref "$PROJECT_REF" --yes
npx --yes supabase db push --remote --yes

echo "4. Deploying all Dragon King Edge Functions..."
FUNCTIONS=(
  "get-player-bootstrap"
  "sync-player-data"
  "get-player-profile"
  "get-player-progression"
  "complete-level"
  "grant-xp"
  "claim-reward"
  "purchase-store-item"
  "perform-royale-spin"
  "claim-pass-reward"
  "claim-event-reward"
  "claim-mail-attachment"
  "get-leaderboard"
  "submit-score"
  "update-player-settings"
  "support-tickets"
  "account-management"
  "social-friends"
  "team-world-requests"
  "campaign-coop"
  "match-lifecycle"
  "voice-signaling"
  "activity-progression"
  "pvp-matchmaking"
)

for fn in "${FUNCTIONS[@]}"; do
  echo "Deploying edge function: ${fn}"
  npx --yes supabase functions deploy "$fn" --remote="$PROJECT_REF" --use-api --yes
done

echo "5. Verifying remote migrations and deployed Edge Functions..."
npx --yes supabase migration list --remote --yes
npx --yes supabase functions list --remote="$PROJECT_REF" --yes

echo "Deployment and verification complete for project ${PROJECT_REF}!"
