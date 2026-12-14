<#
.SYNOPSIS
Preview or clean reproducible build output and the Vite dependency cache.
.EXAMPLE
.\scripts\clean-temp.ps1
.EXAMPLE
.\scripts\clean-temp.ps1 -Apply -WhatIf
.EXAMPLE
.\scripts\clean-temp.ps1 -Apply
.NOTES
Run from a Git checkout. Stop development servers and builds before applying.
Files are removed permanently after confirmation. Empty directories are kept.
#>
[CmdletBinding(SupportsShouldProcess)]
param([switch]$Apply)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$rootPrefix = $projectRoot + [IO.Path]::DirectorySeparatorChar
$reparsePoint = [IO.FileAttributes]::ReparsePoint

function Assert-SafeCheckoutPath {
    for ($path = $PSScriptRoot; $path; $path = Split-Path -Parent $path) {
        if ((Get-Item -LiteralPath $path -Force).Attributes -band $reparsePoint) {
            throw "Cannot run from a junction or symbolic link: $path"
        }
    }
}
Assert-SafeCheckoutPath

foreach ($name in @('GIT_DIR', 'GIT_WORK_TREE', 'GIT_COMMON_DIR', 'GIT_INDEX_FILE', 'GIT_LITERAL_PATHSPECS')) {
    if ([Environment]::GetEnvironmentVariable($name)) {
        throw "Unset $name before running cleanup so Git checks the current checkout."
    }
}

$git = (Get-Command git -CommandType Application | Select-Object -First 1).Source
$checkout = @(& $git -C $projectRoot rev-parse --is-inside-work-tree --show-prefix)
if ($LASTEXITCODE -ne 0 -or ($checkout -join '') -ne 'true') {
    throw "The script must be installed under scripts/ at the root of a Git checkout."
}

# Vite outputs dist/ and node_modules/.vite/. Maven creates the listed target/
# subdirectories.
$generatedDirectories = @(
    'dist'
    'node_modules/.vite'
    'backend/target/classes'
    'backend/target/generated-sources'
    'backend/target/maven-status'
)

function Get-SafeProjectItem([string]$RelativePath) {
    $path = $projectRoot
    foreach ($name in ($RelativePath -split '[\\/]')) {
        # Keep runtime state and nested repositories out of cleanup even if
        # someone placed them inside a build output directory.
        if ($name -in @('.git', 'data', 'uploads') -or $name -like '.env*' -or $name -like '*.db') {
            return
        }
        $path = [IO.Path]::GetFullPath((Join-Path $path $name))
        if (-not $path.StartsWith($rootPrefix, [StringComparison]::OrdinalIgnoreCase)) {
            throw "Path is outside the checkout: $path"
        }
        try {
            $item = Get-Item -LiteralPath $path -Force
        } catch [System.Management.Automation.ItemNotFoundException] {
            return
        }
        if ($item.Attributes -band $reparsePoint) {
            return
        }
        if ($item.PSIsContainer -and (Test-Path -LiteralPath (Join-Path $path '.git'))) {
            return
        }
    }
    return $item
}

function Test-GeneratedDirectory([string]$RelativePath) {
    $directory = Get-SafeProjectItem $RelativePath
    if (-not $directory -or -not $directory.PSIsContainer) {
        return $false
    }
    # Windows may resolve the same directory under a different spelling in the index.
    $protected = @(& $git -C $projectRoot ls-files --cached --others --exclude-standard -- ":(icase,literal)$RelativePath/")
    if ($LASTEXITCODE -ne 0) {
        throw "Git could not check protected paths in $RelativePath."
    }
    if ($protected.Count -gt 0) {
        Write-Warning "Skipping $RelativePath because it contains tracked or non-ignored files."
        return $false
    }
    return $true
}

function Get-GeneratedFiles([string]$RelativePath) {
    $item = Get-SafeProjectItem $RelativePath
    if (-not $item) {
        return
    }
    if (-not $item.PSIsContainer) {
        return [pscustomobject]@{
            RelativePath = $RelativePath
            Length = $item.Length
            LastWriteTimeUtc = $item.LastWriteTimeUtc
            CreationTimeUtc = $item.CreationTimeUtc
        }
    }
    foreach ($child in Get-ChildItem -LiteralPath $item.FullName -Force) {
        Get-GeneratedFiles (Join-Path $RelativePath $child.Name)
    }
}

$candidates = @(foreach ($directory in $generatedDirectories) {
    if (Test-GeneratedDirectory $directory) {
        Get-GeneratedFiles $directory
    }
})
$bytes = ($candidates | Measure-Object -Property Length -Sum).Sum
Write-Output "Checkout: $projectRoot"
foreach ($file in ($candidates | Sort-Object RelativePath)) {
    '{0,12} B  {1}' -f $file.Length, $file.RelativePath
}
'Candidates: {0} files ({1:N2} MiB)' -f $candidates.Count, ($bytes / 1MB)

if ($candidates.Count -eq 0) {
    return
}
if (-not $Apply) {
    Write-Output 'Preview only. Use -Apply to review the list and confirm deletion.'
    return
}
if (-not $PSCmdlet.ShouldProcess($projectRoot, "Delete the $($candidates.Count) listed files")) {
    return
}
if ((Read-Host 'Stop running builds and servers, then type DELETE to remove the listed files') -cne 'DELETE') {
    Write-Output 'Cancelled. No files deleted.'
    return
}

# Recheck Git protection and operate only on paths from the confirmed preview.
Assert-SafeCheckoutPath
$eligible = @(foreach ($directory in $generatedDirectories) {
    if (Test-GeneratedDirectory $directory) {
        $directory.Replace('/', [IO.Path]::DirectorySeparatorChar) + [IO.Path]::DirectorySeparatorChar
    }
})
$deleted = 0
foreach ($file in $candidates) {
    $relative = $file.RelativePath
    $current = Get-SafeProjectItem $relative
    $isEligible = $eligible.Where({ $relative.StartsWith($_, [StringComparison]::OrdinalIgnoreCase) }).Count -gt 0
    if (-not $isEligible -or -not $current -or $current.PSIsContainer -or
        $current.Length -ne $file.Length -or $current.LastWriteTimeUtc -ne $file.LastWriteTimeUtc -or
        $current.CreationTimeUtc -ne $file.CreationTimeUtc) {
        Write-Warning "Skipping a changed or protected file: $relative"
        continue
    }
    try {
        Remove-Item -LiteralPath $current.FullName -Force -Confirm:$false -ErrorAction Stop
        $deleted++
    } catch {
        Write-Warning "Could not delete ${relative}: $($_.Exception.Message)"
    }
}
'Deleted: {0} of {1} listed files.' -f $deleted, $candidates.Count
if ($deleted -ne $candidates.Count) {
    throw 'Some listed files were skipped or could not be deleted. Run a new preview for the remaining files.'
}
