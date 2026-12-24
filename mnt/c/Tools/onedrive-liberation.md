# Liberating Windows from OneDrive

OneDrive redirects Desktop, Documents, Pictures and Downloads into a synced
folder. When it misbehaves, basic file operations fail and the fix is not
obvious. This removes it completely and makes it stay removed.

Verified on Windows 11. Takes about 20 minutes plus a reboot.

## 0. Before you start

If any file shows a cloud icon rather than a green tick, it is a placeholder.
Unlinking OneDrive with placeholders present leaves files that will not open.

Open OneDrive settings and choose "Always keep on this device", then "Download
all files". Wait for every icon to turn green.

Back up. `robocopy %USERPROFILE% D:\backup\profile /E /XJ /R:1 /W:1` is enough.

## 1. Copy everything back to real folders

Do this while OneDrive is still installed and running, so placeholders hydrate.

Save as `C:\Tools\onedrive-migrate.ps1`:

[script]

Dry run first, then for real:

    cd $env:USERPROFILE
    .\onedrive-migrate.ps1 -DryRun
    .\onedrive-migrate.ps1

Verify the destinations before deleting anything from OneDrive.

## 2. Unlink

OneDrive tray icon, gear, Settings, Account, "Unlink this PC".

## 3. Restore the known folders

For each of Desktop, Documents, Pictures, Downloads: right-click, Properties,
Location, Restore Default, then move contents out of OneDrive.

## 4. Uninstall

Elevated PowerShell. Check elevation first:

    (New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent())).IsInRole([Security.Principal.WindowsBuiltinRole]::Administrator)

Must print True. Then:

    winget uninstall --id Microsoft.OneDrive --accept-source-agreements

If winget does not know it:

    Get-AppxPackage -AllUsers *OneDrive* | Remove-AppxPackage -AllUsers

## 5. Block it permanently

    New-Item -Path 'HKLM:\SOFTWARE\Policies\Microsoft\Windows\OneDrive' -Force | Out-Null
    Set-ItemProperty -Path 'HKLM:\SOFTWARE\Policies\Microsoft\Windows\OneDrive' -Name DisableFileSyncNGSC -Value 1 -Type DWord

## 6. Remove leftovers

    Get-Process OneDrive -ErrorAction SilentlyContinue | Stop-Process -Force
    Remove-Item "$env:LOCALAPPDATA\Microsoft\OneDrive" -Recurse -Force -ErrorAction SilentlyContinue
    Remove-Item "$env:PROGRAMDATA\Microsoft\OneDrive" -Recurse -Force -ErrorAction SilentlyContinue

Leave `%USERPROFILE%\OneDrive` until you have compared it with your copies.

## 7. Explorer sidebar

In `regedit`, delete `HKEY_CLASSES_ROOT\CLSID\{018D5C66-4533-4307-9B53-224DE2ED1FE6}`.

## 8. Install the guard

Feature updates restore OneDrive. A scheduled task that re-applies the block and
notifies you is the difference between a fix and a recurring chore.

Save as `C:\Tools\onedrive-guard.ps1`:

[script]

Test it elevated. Then register two tasks:

    schtasks /create /tn "OneDrive Guard" /tr "powershell -NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File C:\Tools\onedrive-guard.ps1" /sc onlogon /rl highest /f
    schtasks /create /tn "OneDrive Guard Daily" /tr "powershell -NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File C:\Tools\onedrive-guard.ps1" /sc daily /st 12:00 /rl highest /f

Silent when clean. On a reappearance it kills the process, removes the package,
re-applies the policy, writes a Warning to the Application log under source
`OneDriveGuard`, and shows a balloon.

## 9. Reboot and verify

    Get-AppxPackage *OneDrive*
    Get-Process OneDrive -ErrorAction SilentlyContinue
    Get-ItemProperty 'HKLM:\SOFTWARE\Policies\Microsoft\Windows\OneDrive' | Select DisableFileSyncNGSC

Want nothing, an error, and 1.

## Traps

- **"Access is denied" on the policy** — the window is not elevated. Win+X, Terminal (Admin). Check with the elevation one-liner above.
- **Rename of `OneDriveSetup.exe` fails even as admin** — System32 is TrustedInstaller-owned. Either `takeown` and `icacls` first, or skip it; the policy is what matters.
- **`Get-AppxPackage -AllUsers` denied** — needs elevation. Drop `-AllUsers` to remove only for the current user.
- **Files will not open after unlinking** — placeholders were never hydrated. Sign back in, download all
