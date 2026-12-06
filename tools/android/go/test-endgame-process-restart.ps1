param(
    [Parameter(Mandatory)][string]$Adb,
    [Parameter(Mandatory)][ValidatePattern('^emulator-\d+$')][string]$Device,
    [Parameter(Mandatory)][string]$OutputDirectory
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

# Observe the driver and the checkpoint from this PowerShell session.
$stage = Start-ThreadJob -ArgumentList $adbExecutable,$Device,"$testClass#saveAndWaitForProcessDeath",$token,$runner,$stageLog -ScriptBlock {
    param($adbPath, $serial, $case, $testToken, $instrumentRunner, $log)
    & $adbPath -s $serial shell am instrument -w -r -e class $case -e goEndgameRestartToken $testToken $instrumentRunner *> $log
    $LASTEXITCODE
}
try {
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
    Remove-Job $stage -Force
}

$verifyLog = Join-Path $output 'restored-instrumentation.log'
$verifyArguments = @('shell','am','instrument','-w','-r','-e','class',"$testClass#reopenCheckpointAfterProcessDeath",
    '-e','goEndgameRestartToken',$token,$runner)
& $adbExecutable -s $Device @verifyArguments *> $verifyLog
$verifyExit = $LASTEXITCODE
$restored = Get-Content -LiteralPath $verifyLog -Raw
if ($verifyExit -or $restored -notmatch '(?m)^OK \(1 test\)\s*$' -or
    $restored -notmatch 'INSTRUMENTATION_CODE: -1' -or $restored -match 'FAILURES!!!|shortMsg=|INSTRUMENTATION_FAILED') {
    throw "Restore verification failed. See $verifyLog"
}
Get-Content -LiteralPath $verifyLog -Tail 12
