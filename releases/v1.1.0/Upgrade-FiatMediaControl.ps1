#requires -Version 7.0
<##
Update a debug APK, retaining all Fiat preferences. Version 1.0.0 cloud builds
used a throwaway signing key. Opt into the one-time reinstall only after a
validated backup exists. Requires an authorized ADB connection; never root.
##>
param(
    [Parameter(Mandatory = $true)][string]$Apk,
    [string]$Adb = 'adb',
    [string]$Serial = '',
    [string]$BackupDirectory = (Join-Path $PSScriptRoot 'fiat-settings-backups'),
    [switch]$AllowSigningKeyMigration
)
$ErrorActionPreference = 'Stop'
$package = 'com.fiatmediacontrol'
$apkPath = (Resolve-Path -LiteralPath $Apk).Path
function Invoke-Adb([string[]]$Arguments, [string]$InputText = '', [switch]$AllowFailure) {
    $info = [Diagnostics.ProcessStartInfo]::new()
    $info.FileName = $Adb
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    $info.RedirectStandardInput = $true
    $info.StandardInputEncoding = [Text.UTF8Encoding]::new($false)
    if ($Serial) { $info.ArgumentList.Add('-s'); $info.ArgumentList.Add($Serial) }
    foreach ($argument in $Arguments) { $info.ArgumentList.Add($argument) }
    $process = [Diagnostics.Process]::Start($info)
    $stdout = $process.StandardOutput.ReadToEndAsync()
    $stderr = $process.StandardError.ReadToEndAsync()
    if ($InputText) { $process.StandardInput.Write($InputText) }
    $process.StandardInput.Close()
    $process.WaitForExit()
    $result = [pscustomobject]@{ Code = $process.ExitCode; Output = $stdout.Result; Error = $stderr.Result }
    $process.Dispose()
    if ($result.Code -ne 0 -and !$AllowFailure) { throw "ADB failed: $($result.Output) $($result.Error)" }
    return $result
}
function Assert-PreferenceXml([string]$Text) {
    $document = [xml]$Text
    if ($document.DocumentElement.Name -ne 'map') { throw 'The preference backup is not an Android preferences map. Nothing was uninstalled.' }
}

$null = Invoke-Adb @('get-state')
$installed = Invoke-Adb @('shell', 'pm', 'path', $package) -AllowFailure
$backup = ''
$backupPath = ''
if ($installed.Output.Contains('package:')) {
    $null = Invoke-Adb @('shell', 'am', 'force-stop', $package)
    $saved = Invoke-Adb @('exec-out', 'run-as', $package, 'cat', 'shared_prefs/fiat.xml') -AllowFailure
    if ($saved.Code -eq 0) { $backup = $saved.Output }
    elseif (($saved.Output + $saved.Error).Contains('No such file or directory')) { $backup = '<?xml version="1.0" encoding="utf-8"?><map />' }
    else { throw 'Could not back up the installed debug app using run-as. Nothing was uninstalled.' }
    Assert-PreferenceXml $backup
    $null = New-Item -ItemType Directory -Force -Path $BackupDirectory
    $backupPath = Join-Path $BackupDirectory ("fiat-{0}-{1}.xml" -f (Get-Date -Format 'yyyyMMdd-HHmmss'), [Guid]::NewGuid().ToString('N'))
    [IO.File]::WriteAllText($backupPath, $backup, [Text.UTF8Encoding]::new($false))
    Assert-PreferenceXml ([IO.File]::ReadAllText($backupPath))
    Write-Host "Settings backup saved: $backupPath"
}

$install = Invoke-Adb @('install', '-r', $apkPath) -AllowFailure
if ($install.Code -ne 0) {
    if (!(($install.Output + $install.Error).Contains('INSTALL_FAILED_UPDATE_INCOMPATIBLE'))) {
        throw "Installation failed; existing app retained. $($install.Output) $($install.Error)"
    }
    if (!$AllowSigningKeyMigration) {
        throw 'Signing keys differ. Backup is saved. Re-run with -AllowSigningKeyMigration to reinstall and restore those settings.'
    }
    if (!$backup -or !(Test-Path -LiteralPath $backupPath)) { throw 'No verified backup; refusing to uninstall.' }
    # Android package operations only. No user filesystem paths are removed.
    $null = Invoke-Adb @('uninstall', $package)
    try {
        $null = Invoke-Adb @('install', $apkPath)
        $null = Invoke-Adb @('shell', "run-as $package sh -c 'mkdir -p shared_prefs; cat > shared_prefs/fiat.xml'") -InputText $backup
        $restored = Invoke-Adb @('exec-out', 'run-as', $package, 'cat', 'shared_prefs/fiat.xml')
        Assert-PreferenceXml $restored.Output
        if ($restored.Output.Trim() -cne $backup.Trim()) { throw 'Restored preferences did not match the backup.' }
        Write-Host 'Signing-key migration complete; all saved preferences restored and verified.'
    } catch { throw "Upgrade needs recovery. Keep this settings backup: $backupPath. $($_.Exception.Message)" }
}
$null = Invoke-Adb @('shell', 'am', 'start', '-W', '-n', "$package/.ui.MainActivity")
Write-Host 'Fiat Media Control updated. Grant Nearby devices / notifications again if Android asks.'
