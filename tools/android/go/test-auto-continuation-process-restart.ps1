param(
    [Parameter(Mandatory)][string]$Adb,
    [Parameter(Mandatory)][string]$Device,
    [Parameter(Mandatory)][string]$OutputDirectory,
    [ValidateSet(9, 13, 19)][int]$BoardSize = 9
)

$ErrorActionPreference = 'Stop'
$adbExecutable = (Resolve-Path -LiteralPath $Adb).Path
$app = 'com.masterofchessstrategy'
$process = "${app}:go_formal_qa"
$activity = "$app/.ui.GoFormalProcessCheckActivity"
$runner = "$app.test/androidx.test.runner.AndroidJUnitRunner"
$selector = "$app.games.go.data.GoFormalProcessCheckpointInstrumentedTest#seed"

function Invoke-Device([string[]]$Arguments) {
    $value = & $adbExecutable -s $Device @Arguments 2>&1
    if ($LASTEXITCODE) { throw ($value | Out-String) }
    ($value | Out-String).Trim()
}

function Get-OwnerPid {
    $value = & $adbExecutable -s $Device shell pidof $process 2>$null
    if ($LASTEXITCODE -eq 1 -and !$value) { return $null }
    if ($LASTEXITCODE -or $value -notmatch '^\d+$') { throw 'Unexpected Go QA process identity' }
    [int]$value
}

function Stop-Owner([int]$OwnerPid) {
    if ((Get-OwnerPid) -ne $OwnerPid) { throw 'Go QA process identity changed before SIGKILL' }
    $null = Invoke-Device @('shell', 'run-as', $app, 'kill', '-9', "$OwnerPid")
    $wait = [Diagnostics.Stopwatch]::StartNew()
    while (Get-OwnerPid) {
        if ($wait.Elapsed.TotalSeconds -gt 10) { throw 'Go QA process did not exit' }
        Start-Sleep -Milliseconds 200
    }
}

function Start-Owner([string]$Database, [string]$MatchId, [switch]$InspectTerminal) {
    if (Get-OwnerPid) { throw 'A Go QA process is already active' }
    $terminal = $InspectTerminal.IsPresent.ToString().ToLowerInvariant()
    $output = Invoke-Device @('shell', 'am', 'start', '-W', '-n', $activity, '--es', 'owned_database', $Database,
        '--es', 'match_id', $MatchId, '--ez', 'inspect_continuation', 'true', '--ez', 'inspect_terminal', $terminal)
    if ($output -notmatch '(?m)^Status: ok\s*$') { throw "Could not start the Go QA activity: $output" }
    $owner = Get-OwnerPid
    if (!$owner) { throw 'Go QA process did not start' }
    $owner
}

function Wait-Receipt([string]$Path, [string]$Database, [int]$OwnerPid, [string]$Phase, [int]$GameNumber) {
    $wait = [Diagnostics.Stopwatch]::StartNew()
    while ($wait.Elapsed.TotalSeconds -lt 60) {
        if ((Get-OwnerPid) -ne $OwnerPid) { throw 'Go QA process exited before completing the handoff' }
        $raw = & $adbExecutable -s $Device shell run-as $app cat $Path 2>$null
        if ($LASTEXITCODE -eq 0) {
            $proof = $raw | ConvertFrom-Json
            if ($proof.pid -eq $OwnerPid -and $proof.database -ceq $Database -and $proof.phase -eq $Phase -and
                $proof.series_game -eq $GameNumber) { return $proof }
        }
        Start-Sleep -Milliseconds 500
    }
    throw "No $Phase receipt at $Path"
}

function Assert-Handoff($Proof, $Terminal) {
    if ($Proof.match_id -ceq $Terminal.match_id -or $Proof.match_id -cnotmatch '^[0-9a-f-]{36}$' -or
        $Proof.board_size -ne $BoardSize -or $Proof.automatic -ne $true -or $Proof.human_player -or $Proof.auto_continue -ne $true -or
        $Proof.paused -ne $true -or $Proof.series_limit -ne 3 -or $Proof.current_player -ne 'BLACK' -or
        $Proof.opening_sha256 -cne $Terminal.opening_sha256 -or $Proof.opening_event_count -ne 2 -or $Proof.event_count -ne 2) {
        throw 'Cold start did not keep the same opening and paused automatic series on game 3 of 3'
    }
    if ($Proof.archive_count -ne 1 -or $Proof.record_count -ne 1 -or $Proof.projection_count -ne 1 -or
        $Proof.ranked_settlement_count -ne 0 -or $Proof.first_archive_id -cne $Terminal.first_archive_id -or
        $Proof.first_record_id -cne $Terminal.first_archive_id -or $Proof.first_projection_id -cne $Terminal.first_archive_id -or
        $Proof.first_archive_time -ne $Terminal.first_archive_time -or $Proof.first_record_time -ne $Terminal.first_archive_time) {
        throw 'The resumed series did not preserve exactly one original archive and its public record'
    }
}

if ((Invoke-Device @('shell', 'getprop', 'sys.boot_completed')) -ne '1') { throw 'Android device is not ready' }
if (Get-OwnerPid) { throw 'A Go QA process is already active' }
$out = (New-Item -ItemType Directory -Path $OutputDirectory).FullName
foreach ($mode in @('continuation-reserved', 'continuation-projected')) {
    $token = [guid]::NewGuid().ToString()
    $db = "go-formal-process-qa-$token.db"
    $proofPath = "files/go-formal-process-qa/go-formal-process-qa-$token.json"
    $seedLog = Join-Path $out "$mode-seed.log"
    $instrument = @('shell', 'am', 'instrument', '-w', '-r', '-e', 'class', $selector,
        '-e', 'go_process_token', $token, '-e', 'go_process_case', $mode, '-e', 'go_handoff_size', "$BoardSize", $runner)
    & $adbExecutable -s $Device @instrument *> $seedLog
    $code = $LASTEXITCODE
    $seed = Get-Content -LiteralPath $seedLog -Raw
    if ($code -or $seed -notmatch '(?m)^OK \(1 test\)\s*$' -or $seed -notmatch 'INSTRUMENTATION_CODE: -1' -or
        $seed -match 'FAILURES!!!|shortMsg=') {
        throw "Could not seed the exact interrupted state for $mode. See $seedLog"
    }

    # Match the UUID produced by UUID.nameUUIDFromBytes in the instrumentation fixture.
    $hash = [Security.Cryptography.MD5]::HashData([Text.Encoding]::UTF8.GetBytes("${token}:$mode"))
    $hash[6] = ($hash[6] -band 15) -bor 48
    $hash[8] = ($hash[8] -band 63) -bor 128
    $oldMatch = [guid]::ParseExact([Convert]::ToHexString($hash), 'N').ToString()
    $expectedProjections = if ($mode -eq 'continuation-projected') { 1 } else { 0 }
    $owner = $null
    try {
        $owner = Start-Owner $db $oldMatch -InspectTerminal
        $terminal = Wait-Receipt $proofPath $db $owner 'ARCHIVED_TERMINAL' 2
        $terminal | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $out "$mode-terminal.json")
        if ($terminal.board_size -ne $BoardSize -or $terminal.match_id -cne $oldMatch -or $terminal.series_limit -ne 3 -or
            $terminal.archive_count -ne 1 -or !$terminal.first_archive_id -or $terminal.first_archive_time -le 0 -or
            $terminal.opening_sha256 -cnotmatch '^[0-9a-f]{64}$' -or $terminal.ranked_settlement_count -ne 0 -or
            $terminal.record_count -ne $expectedProjections -or $terminal.projection_count -ne $expectedProjections) {
            throw "$mode did not preserve the requested terminal handoff boundary"
        }
        Stop-Owner $owner
        $owner = $null

        $owner = Start-Owner $db $oldMatch
        if ($owner -eq $terminal.pid) { throw 'Cold start reused the terminal QA PID' }
        $first = Wait-Receipt $proofPath $db $owner 'PLAYING' 3
        $first | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $out "$mode-resumed.json")
        Assert-Handoff $first $terminal
        & $adbExecutable -s $Device exec-out screencap -p > (Join-Path $out "$mode-resumed.png")
        if ($LASTEXITCODE) { throw "Could not capture $mode" }
        Stop-Owner $owner
        $owner = $null

        $owner = Start-Owner $db $first.match_id
        if ($owner -in @($terminal.pid, $first.pid)) { throw 'Cold start reused a previous QA PID' }
        $second = Wait-Receipt $proofPath $db $owner 'PLAYING' 3
        $second | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $out "$mode-restored.json")
        Assert-Handoff $second $terminal
        foreach ($field in $first.PSObject.Properties.Name) {
            if ($field -ne 'pid' -and $first.$field -cne $second.$field) {
                throw "$mode changed $field after killing the continued game"
            }
        }
        Write-Output "$mode verified in Go QA processes $($terminal.pid), $($first.pid) and $($second.pid)."
    } finally {
        if ($owner -and (Get-OwnerPid) -eq $owner) { Stop-Owner $owner }
    }
}
