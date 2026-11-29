# Stops all local infrastructure. Data volumes are kept (add -v to `docker compose down` to wipe them).
# Run from anywhere:  .\scripts\dev-down.ps1

Set-Location (Split-Path -Parent $PSScriptRoot)   # repo root

docker compose down

if (Get-Command supabase -ErrorAction SilentlyContinue) {
    supabase stop
} else {
    npx --yes supabase@latest stop
}
