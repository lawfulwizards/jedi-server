# Liberating Windows from OneDrive

A self-contained static web page documenting a complete, verified procedure for
removing Microsoft OneDrive from Windows 11 and keeping it removed — including
copy-back of synced files, unlinking, uninstall, permanent policy block, a
scheduled-task guard that re-applies the block after feature updates, and a
troubleshooting section.

- **No build step.** Two files: `index.html` + `style.css`.
- **No tracking, no external resources, no CDNs.** Fully offline.
- **Dark theme**, responsive (desktop + mobile), sticky table of contents.
- Copy-to-clipboard buttons on every code block (including the two PowerShell
  scripts), via a tiny inline script.

## Contents

The page walks through nine numbered steps plus a traps section:

0. Before you start — hydrate placeholders, back up
1. Copy everything back to real folders (`onedrive-migrate.ps1`)
2. Unlink the PC
3. Restore the known folders
4. Uninstall (winget / AppxPackage)
5. Block it permanently (registry policy)
6. Remove leftovers
7. Explorer sidebar (CLSID cleanup)
8. Install the guard (`onedrive-guard.ps1` + scheduled tasks)
9. Reboot and verify

Traps cover elevation errors, TrustedInstaller-owned files, `-AllUsers`
denied, and un-hydrated placeholders.

## Use

Open `index.html` directly in any browser, or serve the folder:

```bash
python -m http.server 8000
# then visit http://localhost:8000
```

## Deploy

Drop the folder into any static host (GitHub Pages, Netlify, Cloudflare Pages,
a plain nginx box). No server logic required.

## Source

Derived from a verified Windows 11 procedure (~20 minutes plus a reboot). The
PowerShell scripts are embedded in the page with copy buttons.

## License

MIT — see [LICENSE](LICENSE).
