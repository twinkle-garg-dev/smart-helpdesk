# Starts all local infrastructure: Kafka, Redis, MongoDB, Qdrant (docker compose) + local Supabase (CLI).
# Run from anywhere:  .\scripts\dev-up.ps1

$ErrorActionPreference = "Stop"
Set-Location (Split-Path -Parent $PSScriptRoot)   # repo root

# 1. Docker must be running
docker info *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Error "Docker is not running. Start Docker Desktop and try again."
    exit 1
}

# 2. Supabase CLI: use the installed one, otherwise run it through npx (no global install needed)
if (Get-Command supabase -ErrorAction SilentlyContinue) {
    $supabase = @("supabase")
} else {
    Write-Host "supabase CLI not installed, using 'npx supabase' instead."
    $supabase = @("npx", "--yes", "supabase@latest")
}

# 3. Kafka, Redis, MongoDB, Qdrant. --wait returns only when every healthcheck passes.
docker compose up -d --wait
if ($LASTEXITCODE -ne 0) { Write-Error "docker compose failed"; exit 1 }

# --wait does not wait for the one-shot kafka-init job (it creates the Kafka topics), so wait for it here.
$topicExit = docker wait helpdesk-kafka-init
if ($topicExit -ne "0") { Write-Error "kafka-init failed to create the topics (exit $topicExit). See: docker logs helpdesk-kafka-init"; exit 1 }

# 4. Local Supabase (its own set of containers). Prints the API URL and keys.
& $supabase[0] $supabase[1..($supabase.Count - 1)] start
if ($LASTEXITCODE -ne 0) { Write-Error "supabase start failed"; exit 1 }

Write-Host ""
Write-Host "Infrastructure is up:"
Write-Host "  Kafka     localhost:9092   (topics from docs/EVENTS.md created)"
Write-Host "  Redis     localhost:6379"
Write-Host "  MongoDB   localhost:27017"
Write-Host "  Qdrant    http://localhost:6333"
Write-Host "  Supabase  http://127.0.0.1:54321   (Studio: http://127.0.0.1:54323)"
