param(
    [Parameter(Mandatory)][string]$Adb,
    [Parameter(Mandatory)][ValidatePattern('^emulator-\d+$')][string]$Device,
    [Parameter(Mandatory)][string]$OutputDirectory,
    [string]$UpgradeTestApk,
    [ValidateSet('31-to-34','34-to-37','37-restart')][string]$Scenario
)

$ErrorActionPreference = 'Stop'
$adbExecutable = (Resolve-Path -LiteralPath $Adb).Path
$app = 'com.masterofchessstrategy'
$runner = "$app.test/androidx.test.runner.AndroidJUnitRunner"
$testClass = "$app.ui.GoEndgameProcessRestartTest"
$token = [guid]::NewGuid().ToString()

function Invoke-Device([string[]]$arguments) {
    $result = & $adbExecutable -s $Device @arguments 2>&1
    if ($LASTEXITCODE) { throw ($result | Out-String) }
    ($result | Out-String).Trim()
}

if ((Invoke-Device @('shell', 'getprop', 'sys.boot_completed')) -ne '1') { throw 'Emulator is not ready' }
$output = (New-Item -ItemType Directory -Path $OutputDirectory).FullName
$stageLog = Join-Path $output 'interrupted-instrumentation.log'
$ready = "files/go-endgame-restart-$token.pid"

# Keep the original no-argument and 31-to-34 invocation paths.
if (!$Scenario -and $UpgradeTestApk) { $Scenario = '31-to-34' }
if ($Scenario -and !$UpgradeTestApk) { throw 'Supply a test APK for the selected scenario' }
$upgrade = $Scenario -in @('31-to-34','34-to-37')
$legacy = $Scenario -eq '31-to-34'
function Get-UpgradePair([string]$Milestone, [string]$TestOverride) {
    $root = (Resolve-Path "$PSScriptRoot/../../..").Path
    $file = Join-Path $root "docs/releases/manifests/v0.1.0-go-$Milestone.1.json"
    $manifest = Get-Content -LiteralPath $file -Raw | ConvertFrom-Json
    $pair = foreach ($name in 'app-debug.apk', 'app-debug-androidTest.apk') {
        $test = $name -eq 'app-debug-androidTest.apk'
        $override = $test -and $TestOverride
        $path = if ($override) { $TestOverride } else { Join-Path $root $manifest.evidence_root $name }
        $resolved = (Resolve-Path -LiteralPath $path).Path
        $sha = (Get-FileHash -LiteralPath $resolved -Algorithm SHA256).Hash.ToLowerInvariant()
        if (!$override -and $sha -cne $manifest.test.apks.$name) { throw "Archive mismatch: $name" }
        [pscustomobject]@{ Path=$resolved; Sha=$sha; Package=if ($test) { "$app.test" } else { $app } }
    }
    return $pair
}

function Assert-InstalledApk($Apk) {
    $remote = (Invoke-Device @('shell','pm','path',$Apk.Package)) -replace '^package:', ''
    if (!$remote.StartsWith('/data/app/') -or $remote.Contains("`n")) { throw 'Expected a single installed APK' }
    $digest = ((Invoke-Device @('shell','sha256sum',$remote)) -split '\s+')[0]
    if ($digest -cne $Apk.Sha) { throw "Installed APK mismatch: $($Apk.Package)" }
}

function Install-UpgradePair($Pair, [string]$Label) {
    foreach ($apk in $Pair) {
        if ((Invoke-Device @('install','-r','-t',$apk.Path)) -notmatch '(?m)^Success\s*$') {
            throw "Install failed: $($apk.Package)"
        }
        Assert-InstalledApk $apk
        "$Label $($apk.Package) $($apk.Sha)" | Add-Content -LiteralPath "$output/installed.txt"
    }
}

if ($UpgradeTestApk) {
    $avd = if ($legacy) { 'Pixel_7_Pro' } else { 'Pixel_7_Pro_Go33' }
    if (((Invoke-Device @('emu','avd','name')) -split '\r?\n')[0] -cne $avd) { throw "Expected $avd" }
    $afterLabel = if ($legacy) { 'expansion' } else { 'master-life' }
    $after = Get-UpgradePair $afterLabel $UpgradeTestApk
    Assert-InstalledApk $after[0]
    if ($upgrade) {
        $beforeLabel = if ($legacy) { 'chapters' } else { 'expansion' }
        $before = Get-UpgradePair $beforeLabel ''
        try {
            Install-UpgradePair $before $beforeLabel
        } catch {
            Install-UpgradePair $after 'recovery'
            throw
        }
    } else {
        Assert-InstalledApk $after[1]
    }
}

# Observe the driver and the checkpoint from this PowerShell session.
$stage = $null
try {
    $stage = Start-ThreadJob -ArgumentList $adbExecutable,$Device,"$testClass#saveAndWaitForProcessDeath",$token,$runner,$stageLog,$Scenario -ScriptBlock {
        param($adbPath, $serial, $case, $testToken, $instrumentRunner, $log, $scenarioName)
        $params = @('shell','am','instrument','-w','-r','-e','class',$case,'-e','goEndgameRestartToken',$testToken)
        if ($scenarioName -eq '37-restart') { $params += @('-e','goChapterUpgrade',$scenarioName) }
        & $adbPath -s $serial @params $instrumentRunner *> $log
        $LASTEXITCODE
    }
    $deadline = [Diagnostics.Stopwatch]::StartNew()
    $ownerPid = $null
    while ($stage.State -in @('NotStarted', 'Running') -and $deadline.Elapsed.TotalSeconds -lt 45) {
        $candidate = & $adbExecutable -s $Device shell run-as $app cat $ready 2>$null
        if ($LASTEXITCODE -eq 0 -and $candidate -match '^\d+$') {
            $ownerPid = [int]$candidate
            break
        }
        Start-Sleep -Milliseconds 250
    }
    if (!$ownerPid -or (Invoke-Device @('shell', 'pidof', $app)) -ne "$ownerPid") {
        throw "Checkpoint did not identify a live application process. See $stageLog"
    }
    $null = Invoke-Device @('shell', 'run-as', $app, 'kill', '-9', "$ownerPid")
    if (!(Wait-Job $stage -Timeout 15)) { throw 'Interrupted driver did not exit' }
    $stageExit = Receive-Job $stage
    $interrupted = Get-Content -LiteralPath $stageLog -Raw
    if ($interrupted -match '(?m)^OK \(1 test\)' -or $interrupted -notmatch '(?i)process crashed|process died') {
        throw "Missing process-death receipt. See $stageLog"
    }
    "token=$token interrupted_pid=$ownerPid instrument_exit=$stageExit" |
        Set-Content -LiteralPath (Join-Path $output 'identity.txt')
} finally {
    if ($stage) { Remove-Job $stage -Force }
    if ($upgrade) { Install-UpgradePair $after $afterLabel }
}

$verifyLog = Join-Path $output 'restored-instrumentation.log'
$verifyArguments = @('shell','am','instrument','-w','-r','-e','class',"$testClass#reopenCheckpointAfterProcessDeath",
    '-e','goEndgameRestartToken',$token,$runner)
if ($UpgradeTestApk) {
    $verifyArguments = $verifyArguments[0..($verifyArguments.Count - 2)] + @('-e','goChapterUpgrade',$Scenario,$runner)
}
& $adbExecutable -s $Device @verifyArguments *> $verifyLog
$verifyExit = $LASTEXITCODE
$restored = Get-Content -LiteralPath $verifyLog -Raw
if ($verifyExit -or $restored -notmatch '(?m)^OK \(1 test\)\s*$' -or
    $restored -notmatch 'INSTRUMENTATION_CODE: -1' -or $restored -match 'FAILURES!!!|shortMsg=|INSTRUMENTATION_FAILED') {
    throw "Restore verification failed. See $verifyLog"
}
if ($UpgradeTestApk) {
    $labels = switch ($Scenario) {
        '31-to-34' { 'preserved-master','next-master' }
        '34-to-37' { 'old-master','first-new-master' }
        '37-restart' { 'pockets-recovered','pockets-finished' }
    }
    foreach ($label in $labels) {
        $remote = "/sdcard/Android/data/$app/files/$token-$label.png"
        $null = Invoke-Device @('pull',$remote,"$output/$label.png")
    }
}
Get-Content -LiteralPath $verifyLog -Tail 12
