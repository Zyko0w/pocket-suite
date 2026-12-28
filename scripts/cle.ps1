# Pocket Launcher : crée la clé de signature, la donne à GitHub et lance la publication.
# Peut être relancé sans risque : une clé déjà créée est réutilisée, jamais remplacée.
$ErrorActionPreference = 'Stop'
$repo = 'Zyko0w/pocket-suite'
$dir = Join-Path $HOME '.tauri/pocket-launcher'
# Clé créée sous l'ancien nom : elle reste la bonne, en changer bloquerait les mises à jour.
$ancien = Join-Path $HOME '.tauri/pocket-tools'
if ((Test-Path $ancien) -and -not (Test-Path $dir)) { $dir = $ancien }

function Verifie($quoi) { if ($LASTEXITCODE -ne 0) { throw "Echec : $quoi" } }
function Cherche($nom, $dossiers) {
    $c = Get-Command $nom -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($c) { return $c.Source }
    if (-not $dossiers) { return }
    $f = Get-ChildItem $dossiers -Recurse -Filter "$nom.exe" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($f) { return $f.FullName }
}
function Outil($nom, $dossiers, $paquet) {
    $p = Cherche $nom $dossiers
    if (-not $p) {
        Write-Host "Installation de $paquet..." -ForegroundColor Cyan
        winget install --id $paquet -e --accept-source-agreements --accept-package-agreements | Out-Host
        $p = Cherche $nom $dossiers
    }
    if (-not $p) { throw "$nom est introuvable, même après installation de $paquet." }
    return $p
}
function MotDePasse {
    $b = New-Object byte[] 24
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
    return -join ($b | ForEach-Object { $_.ToString('x2') })
}

$npx = Cherche 'npx.cmd'
if (-not $npx) { throw 'Node.js est introuvable : installez-le depuis https://nodejs.org puis relancez.' }
$gh = Outil 'gh' @("$env:ProgramFiles\GitHub CLI") 'GitHub.cli'

$ErrorActionPreference = 'Continue'
& $gh auth token --hostname github.com 2>&1 | Out-Null
$connecte = $LASTEXITCODE -eq 0
$ErrorActionPreference = 'Stop'
if (-not $connecte) {
    Write-Host 'Connectez-vous à GitHub dans le navigateur.' -ForegroundColor Cyan
    & $gh auth login --hostname github.com --git-protocol https --web
    Verifie 'connexion à GitHub'
}

$win = Join-Path $dir 'windows.key'; $winPass = Join-Path $dir 'windows-mot-de-passe.txt'

if (-not (Test-Path $win)) {
    $publiees = & $gh release list --repo $repo --limit 1
    Verifie 'lecture des versions du dépôt'
    if ($publiees) { throw "Des versions sont déjà publiées : remettez la clé d'origine dans $dir. En créer une nouvelle bloquerait les mises à jour." }
}
New-Item -ItemType Directory -Force $dir | Out-Null
if (-not (Test-Path $win)) {
    [IO.File]::WriteAllText($winPass, (MotDePasse))
    & $npx --yes '@tauri-apps/cli@2' signer generate --ci -p ([IO.File]::ReadAllText($winPass)) -w $win | Out-Null
    Verifie 'création de la clé'
}

$secrets = [ordered]@{
    TAURI_SIGNING_PRIVATE_KEY          = [IO.File]::ReadAllText($win).Trim()
    TAURI_SIGNING_PRIVATE_KEY_PASSWORD = [IO.File]::ReadAllText($winPass)
}
foreach ($nom in $secrets.Keys) {
    & $gh secret set $nom --repo $repo --body $secrets[$nom]
    Verifie "envoi de $nom"
}
& $gh variable set POCKETLAUNCHER_UPDATE_PUBKEY --repo $repo --body ([IO.File]::ReadAllText("$win.pub").Trim())
Verifie 'envoi de la clé publique'
& $gh workflow run build.yml --repo $repo --ref main
Verifie 'lancement de la publication'

Write-Host "`nTerminé. La version sort toute seule à la fin de la construction." -ForegroundColor Green
Write-Host "Gardez une copie de ce dossier (Bitwarden, clé USB) : sans lui, plus de mises à jour. $dir" -ForegroundColor Yellow
if (-not $env:SANS_DOSSIER) { Invoke-Item $dir }
