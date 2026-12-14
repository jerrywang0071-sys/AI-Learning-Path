param(
  [Parameter(Mandatory = $true)]
  [string]$Name,

  [Parameter(ValueFromRemainingArguments = $true)]
  [string[]]$Command
)

$ErrorActionPreference = "Stop"

if ($Command.Count -eq 0) {
  throw "Command is required."
}

$logDir = Join-Path (Get-Location) "Log"
New-Item -ItemType Directory -Path $logDir -Force | Out-Null

$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$logPath = Join-Path $logDir "$Name-$stamp.log"

Write-Host "Writing log to $logPath"
& $Command[0] @($Command | Select-Object -Skip 1) 2>&1 | Tee-Object -FilePath $logPath
exit $LASTEXITCODE
