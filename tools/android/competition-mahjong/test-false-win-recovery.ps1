param(
    [Parameter(Mandatory)][string]$Adb,
    [Parameter(Mandatory)][string]$Device,
    [Parameter(Mandatory)][string]$OutputDirectory
)

$ErrorActionPreference = 'Stop'
$adbExecutable = (Resolve-Path -LiteralPath $Adb).Path
$output = (New-Item -ItemType Directory -Path $OutputDirectory).FullName
$app = 'com.masterofchessstrategy'
$processName = "${app}:competition_mahjong_formal_qa"
$token = [guid]::NewGuid().ToString()
$database = "competition-mahjong-process-qa-$token.db"
$receipt = "files/competition-mahjong-process-qa/$token.json"
$seed = "$app.games.competition_mahjong.data.CompetitionMahjongFormalProcessInstrumentedTest#seedWmoKongsMediumFalseWinTable"
$selector = "$app.games.competition_mahjong.data.CompetitionMahjongFalseWinRecoveryInstrumentedTest#verifyFalseWinOnEitherSideOfProcessDeath"

function Invoke-Device([string[]]$Arguments) {
    $result = & $adbExecutable -s $Device @Arguments 2>&1
    if ($LASTEXITCODE) { throw ($result | Out-String) }
    ($result | Out-String).Trim()
}

function New-CaseArguments([string]$Case, [switch]$Reopen) {
    $arguments = @('shell','am','instrument','-w','-r','-e','class',$Case,'-e','mahjong_process_token',$token)
    if ($Reopen) { $arguments += @('-e','mahjong_process_reopen','true') }
    $arguments += "$app.test/androidx.test.runner.AndroidJUnitRunner"
    return ,$arguments
}

function Assert-Case([string]$Log, [int]$Status) {
    $result = Get-Content -LiteralPath $Log -Raw
    if ($Status -ne 0 -or $result -notmatch '(?m)^OK \(1 test\)\s*$' -or
        $result -notmatch '(?m)^INSTRUMENTATION_CODE: -1\s*$' -or
        $result -match 'FAILURES!!!|shortMsg=|INSTRUMENTATION_STATUS_CODE: -\d') {
        throw "The device case did not complete. Inspect $Log."
    }
}

function Invoke-Case([string]$Case, [string]$Name, [switch]$Reopen) {
    $arguments = New-CaseArguments $Case -Reopen:$Reopen
    $log = Join-Path $output "$Name.log"
    & $adbExecutable -s $Device @arguments *> $log
    Assert-Case $log $LASTEXITCODE
}

Invoke-Case $seed 'seed'
$beforeLog = Join-Path $output 'before.log'
$beforeArgs = New-CaseArguments $selector
$before = Start-ThreadJob -ArgumentList @($adbExecutable,$Device,$beforeLog,$beforeArgs) -ScriptBlock {
    param($adbPath,$serial,$log,[string[]]$arguments)
    & $adbPath -s $serial @arguments *> $log
    $LASTEXITCODE
}
try {
    $marker = "/sdcard/Android/data/$app/files/mahjong-false-win-recovery-$token/waiting-for-kill"
    $deadline = [Diagnostics.Stopwatch]::StartNew()
    $markedPid = $null
    while ($before.State -in @('NotStarted','Running') -and $deadline.Elapsed.TotalSeconds -lt 55) {
        $candidate = & $adbExecutable -s $Device shell cat $marker 2>$null
        if ($LASTEXITCODE -eq 0 -and $candidate -match '^[1-9]\d*$') {
            $markedPid = [int]$candidate
            break
        }
        Start-Sleep -Milliseconds 200
    }
    if (!$markedPid) { throw "The test did not reach its committed checkpoint. Inspect $beforeLog." }
    $first = Invoke-Device @('shell','run-as',$app,'cat',$receipt) | ConvertFrom-Json
    $qaPid = [int]$first.pid
    if ($first.database -cne $database -or $qaPid -ne $markedPid -or
        (Invoke-Device @('shell','pidof',$processName)) -cne "$qaPid") {
        throw 'The receipt does not identify the live dedicated Mahjong test process.'
    }
    Invoke-Device @('shell','run-as',$app,'kill','-9',"$qaPid") | Out-Null
    if (!(Wait-Job $before -Timeout 15)) { throw "The tester did not confirm process exit. Inspect $beforeLog." }
    $beforeStatus = Receive-Job $before
    Assert-Case $beforeLog $beforeStatus
} finally {
    Remove-Job $before -Force
}
Invoke-Case $selector 'after' -Reopen
$last = Invoke-Device @('shell','run-as',$app,'cat',$receipt) | ConvertFrom-Json
Invoke-Device @('pull',"/sdcard/Android/data/$app/files/mahjong-false-win-recovery-$token",$output) | Out-Null
"Recovered $database across PIDs $qaPid and $($last.pid). Evidence in $output."
