<#
  Sends a number of synthetic transactions through the whole pipeline and measures how long
  it takes until the database has stored all of them.

  Usage (app and Docker containers running):
      .\scripts\load-test.ps1                      # 50,000 events
      .\scripts\load-test.ps1 -Events 100000

  Prints two numbers:
    produce rate    : how fast events were sent to Kafka
    end-to-end rate : events stored in PostgreSQL per second, from the first send until the
                      consumer had stored the last one (this is the number to quote)
  Close other heavy programs first (browser tabs, Ollama) so the result is repeatable.
#>
param(
    [int]$Events = 50000,
    [int]$BatchSize = 10000,
    [string]$BaseUrl = "http://localhost:8080",
    [int]$TimeoutMinutes = 30
)

$ErrorActionPreference = "Stop"

$before = (Invoke-RestMethod "$BaseUrl/api/stats").transactions
Write-Host "Transactions in database before: $before"

$sent = 0
$watch = [System.Diagnostics.Stopwatch]::StartNew()
while ($sent -lt $Events) {
    $n = [Math]::Min($BatchSize, $Events - $sent)
    $result = Invoke-RestMethod -Method Post "$BaseUrl/api/generator/run?events=$n"
    $sent += $result.sent
    Write-Host ("Sent {0} / {1}" -f $sent, $Events)
}
$produceSeconds = $watch.Elapsed.TotalSeconds

$target = $before + $sent
$deadline = (Get-Date).AddMinutes($TimeoutMinutes)
do {
    Start-Sleep -Seconds 1
    $now = (Invoke-RestMethod "$BaseUrl/api/stats").transactions
    Write-Host ("Stored {0} / {1}" -f ($now - $before), $sent)
} while ($now -lt $target -and (Get-Date) -lt $deadline)
$watch.Stop()

if ($now -lt $target) {
    Write-Warning "Timed out: only $($now - $before) of $sent events were stored."
}

$total = $watch.Elapsed.TotalSeconds
$stored = $now - $before
Write-Host ""
Write-Host "Events sent:          $sent"
Write-Host "Events stored:        $stored"
Write-Host ("Produce rate:         {0:N0} events/s" -f ($sent / $produceSeconds))
Write-Host ("End-to-end rate:      {0:N0} events/s  ({1:N1} s in total)" -f ($stored / $total), $total)
Write-Host ""
Write-Host "Now read p95 latency from Grafana (http://localhost:3000) or Prometheus (http://localhost:9090)."
