param(
    [Parameter(Mandatory)] [string] $AppApk,
    [Parameter(Mandatory)] [string] $TestApk,
    [Parameter(Mandatory)] [string] $EvidenceDirectory,
    [string] $Adb = 'E:/Backend_Env/SDK/platform-tools/adb.exe'
)

$ErrorActionPreference = 'Stop'
$package = 'com.masterofchessstrategy'
$component = "$package/.ui.FangqiProcessCheckActivity"
$test = "$package.games.lanzhou_mahjong.LanzhouMahjongAutoProcessCheckpointTest"
$evidence = (New-Item -ItemType Directory -Path $EvidenceDirectory).FullName

function Device {
    $result = & $Adb -s emulator-5554 @args
    if ($LASTEXITCODE) { throw "ADB command failed: $($args[0])" }
    $result
}

function InstallVerified([string] $file, [string] $name) {
    $hash = (Get-FileHash -LiteralPath $file).Hash.ToLowerInvariant()
    if ((Device install -r -t (Resolve-Path -LiteralPath $file).Path) -notcontains 'Success') {
        throw "Installation failed for $name"
    }
    $installed = (Device shell pm path $name) -replace '^package:', ''
    if (((Device shell sha256sum $installed) -split '\s+')[0] -cne $hash) { throw "Installed APK mismatch: $name" }
    $hash
}

function Inspect([string] $phase) {
    $file = Join-Path $output "$phase.log"
    Device shell am instrument -w -r -e class $test -e owned_database $database -e phase $phase -e scenario $scenario `
        "$package.test/androidx.test.runner.AndroidJUnitRunner" | Set-Content $file
    $raw = Get-Content $file -Raw
    if ($raw -notmatch '(?m)^OK \(1 test\)\s*$' -or $raw -notmatch 'INSTRUMENTATION_CODE: -1') {
        Get-Content $file -Tail 35 | Write-Host
        throw "Checkpoint verification failed: $scenario / $phase"
    }
    $proof = (Device shell run-as $package cat "files/lanzhou-auto-process-qa/$databaseId-$phase.json") -join "`n"
    $proof | Set-Content (Join-Path $output "$phase.json")
    $proof
}

function Ui {
    $null = Device shell uiautomator dump $remoteUi
    [xml] ((Device shell cat $remoteUi) -join "`n")
}

function WaitNode([string] $query, [switch] $scroll) {
    for ($i = 0; $i -lt 8; $i++) {
        $tree = Ui
        $node = $tree.SelectSingleNode($query)
        if ($null -ne $node) { return $node }
        if ($scroll) {
            $container = $tree.SelectSingleNode("//node[@scrollable='true' and @package='$package']")
            if ($container -and $container.bounds -match '^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$') {
                $x = [int](([int]$Matches[1] + [int]$Matches[3]) / 2)
                $top = [int]$Matches[2]
                $height = [int]$Matches[4] - $top
                $null = Device shell input swipe $x ([int]($top + $height * 0.80)) $x ([int]($top + $height * 0.30)) 400
            }
        }
    }
    $tree.Save((Join-Path $output 'unmatched.xml'))
    throw "Missing UI node: $query"
}

function Tap([string] $query, [switch] $scroll) {
    $node = WaitNode $query -scroll:$scroll
    while ($node.clickable -ne 'true' -and $node.ParentNode.Name -eq 'node') { $node = $node.ParentNode }
    if ($node.clickable -ne 'true' -or $node.bounds -notmatch '^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$') {
        throw "UI node cannot be tapped: $query"
    }
    $x = [int](([int]$Matches[1] + [int]$Matches[3]) / 2)
    $y = [int](([int]$Matches[2] + [int]$Matches[4]) / 2)
    $null = Device shell input tap $x $y
}

function OpenSeries([string] $label) {
    $null = Device shell am start -W -n $component --es owned_database $database
    Tap "//node[@text='兰州麻将']"
    Tap "//node[@text='自动演局']" -scroll
    $null = WaitNode "//node[@text='第 2 盘，共 2 盘']"
    $expected = if ($scenario -eq 'paused') { '继续演局' } else { '已达到连续演局上限' }
    $node = WaitNode "//node[@text='$expected']" -scroll
    $node.OwnerDocument.Save((Join-Path $output "$label.xml"))
    $image = Join-Path $output "$label.png"
    & $Adb -s emulator-5554 exec-out screencap -p > $image
    if ($LASTEXITCODE -or (Get-Item -LiteralPath $image).Length -lt 1024) { throw 'Screenshot failed' }
    $pidText = Device shell pidof $package
    if ($pidText -notmatch '^\d+$') { throw 'Cannot identify a single UI process' }
    $pidText
}

function StopOwnedHost {
    $activity = (Device shell dumpsys activity activities) -join "`n"
    $activity | Set-Content (Join-Path $output 'before-stop-activities.txt')
    if ($activity -notmatch '(?m)^\s*(?:topResumedActivity=|mResumedActivity[:=]\s*)ActivityRecord\{[^\r\n]*\bcom\.masterofchessstrategy/\.ui\.FangqiProcessCheckActivity(?:\s|})') {
        throw 'Owned fixture must be the resumed activity'
    }
    $processes = @(Device shell ps -A -o NAME | Where-Object { $_ -match '^com\.masterofchessstrategy(?::|$)' })
    if ($processes.Count -ne 1 -or $processes[0] -ne $package) { throw 'Another application process is running' }
    $null = Device shell am force-stop $package
    $remaining = & $Adb -s emulator-5554 shell pidof $package
    if ($remaining -or $LASTEXITCODE -ne 1) { throw 'The owned UI process did not stop' }
}

if ((Device emu avd name) -notcontains 'Pixel_7_Pro') { throw 'This check requires the owned Pixel 7 Pro emulator' }
$appHash = InstallVerified $AppApk $package
$testHash = InstallVerified $TestApk "$package.test"
$runs = foreach ($scenario in @('paused', 'terminal')) {
    $output = (New-Item -ItemType Directory (Join-Path $evidence $scenario)).FullName
    $id = [guid]::NewGuid()
    $databaseId = "fangqi-process-qa-$id"
    $database = "$databaseId.db"
    $remoteUi = "/data/local/tmp/mocs-lanzhou-series-$id.xml"
    $expectedProof = Inspect 'seed'
    $oldPid = OpenSeries 'before'
    StopOwnedHost
    $newPid = OpenSeries 'after'
    if ($newPid -eq $oldPid) { throw "The reopened UI reused process $oldPid" }
    if ((Inspect 'inspect') -cne $expectedProof) { throw "Restored checkpoint changed: $scenario" }
    @{ scenario=$scenario; database=$database; previous_pid=$oldPid; restarted_pid=$newPid; checkpoint_unchanged=$true }
}
@{ app_apk_sha256=$appHash; test_apk_sha256=$testHash; runs=@($runs) } |
    ConvertTo-Json -Depth 6 | Set-Content (Join-Path $evidence 'process-receipt.json')
