// Best-effort detection of the game / app in the foreground (Windows), used to name clips.
const { execFile } = require('child_process');

const PS = `
Add-Type @"
using System; using System.Runtime.InteropServices;
public class YoFg { [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
[DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, out uint p); }
"@
$pid2 = 0; [void][YoFg]::GetWindowThreadProcessId([YoFg]::GetForegroundWindow(), [ref]$pid2)
$p = Get-Process -Id $pid2 -ErrorAction SilentlyContinue
if ($p) { $d = $p.MainModule.FileVersionInfo.FileDescription; if (-not $d) { $d = $p.ProcessName }; Write-Output ($p.ProcessName + '|' + $d + '|' + $p.MainWindowTitle) }
`;

const IGNORE = /^(explorer|yo ?clip|electron|searchhost|shellexperiencehost|applicationframehost|textinputhost|lockapp)$/i;

function foregroundApp() {
  return new Promise((resolve) => {
    if (process.platform !== 'win32') return resolve('');
    execFile('powershell.exe', ['-NoProfile', '-NonInteractive', '-ExecutionPolicy', 'Bypass', '-Command', PS],
      { windowsHide: true, timeout: 5000 }, (err, stdout) => {
        if (err || !stdout) return resolve('');
        const [proc, desc, title] = stdout.trim().split('|');
        if (!proc || IGNORE.test(proc)) return resolve('');
        let name = (desc || '').trim();
        if (!name || /^(launcher|game|client|application)$/i.test(name) || name.length > 40) name = (title || proc).trim();
        name = name.replace(/\s*-\s*(Shipping|Win64|x64).*$/i, '').replace(/\.exe$/i, '');
        resolve(name.slice(0, 40));
      });
  });
}
module.exports = { foregroundApp };
