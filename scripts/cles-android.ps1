# Clés de signature Android de Pocket Launcher, Pocket Torrent et Pocket Calendar : les crée, les donne à
# GitHub et affiche leurs empreintes, à recopier dans Catalog.kt.
# Peut être relancé sans risque : une clé déjà créée est réutilisée, jamais remplacée.
$ErrorActionPreference = 'Stop'
$apps = @(
    @{ nom = 'pocketlauncher'; depot = 'Zyko0w/pocket-suite' }
    @{ nom = 'pockettorrent'; depot = 'Zyko0w/pocket-torrent' }
    @{ nom = 'pocketcalendar'; depot = 'Zyko0w/pocket-calendar' }
)
function Verifie($quoi) { if ($LASTEXITCODE -ne 0) { throw "Echec : $quoi" } }
function Keytool {
    $c = Get-Command keytool -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($c) { return $c.Source }
    $f = Get-ChildItem "$env:ProgramFiles\Eclipse Adoptium", "$env:ProgramFiles\Java", "$env:ProgramFiles\Android" -Recurse -Filter keytool.exe -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($f) { return $f.FullName }
}
function MotDePasse {
    $b = New-Object byte[] 24
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
    return -join ($b | ForEach-Object { $_.ToString('x2') })
}

$gh = (Get-Command gh -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1).Source
if (-not $gh) { throw 'GitHub CLI est introuvable : winget install GitHub.cli, puis gh auth login.' }
$keytool = Keytool
if (-not $keytool) {
    winget install --id EclipseAdoptium.Temurin.21.JDK -e --accept-source-agreements --accept-package-agreements | Out-Host
    $keytool = Keytool
}
if (-not $keytool) { throw 'keytool est introuvable, même après installation de Java.' }

$empreintes = foreach ($app in $apps) {
    $dir = Join-Path $HOME ".tauri/android/$($app.nom)"
    $cle = Join-Path $dir "$($app.nom).jks"; $mdp = Join-Path $dir 'mot-de-passe.txt'
    if (-not (Test-Path $cle)) {
        $connue = & $gh variable list --repo $app.depot --json name --jq '.[] | select(.name == \"ANDROID_CERT\") | .name'
        Verifie "lecture des variables de $($app.depot)"
        if ($connue) { throw "$($app.depot) a déjà une clé : remettez-la dans $dir. En créer une autre bloquerait les mises à jour." }
        New-Item -ItemType Directory -Force $dir | Out-Null
        [IO.File]::WriteAllText($mdp, (MotDePasse))
        & $keytool -genkeypair -keystore $cle -storetype PKCS12 -alias $app.nom -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=$($app.nom)" -storepass:file $mdp
        Verifie 'création de la clé'
    }
    $der = Join-Path $env:TEMP "$($app.nom).cer"
    & $keytool -exportcert -keystore $cle -alias $app.nom -storepass:file $mdp -file $der
    Verifie 'lecture du certificat'
    $empreinte = (Get-FileHash $der -Algorithm SHA256).Hash.ToLower()
    Remove-Item $der
    # Par l'entrée standard : rien de secret dans la liste des processus.
    [Convert]::ToBase64String([IO.File]::ReadAllBytes($cle)) | & $gh secret set ANDROID_KEYSTORE_BASE64 --repo $app.depot
    Verifie 'envoi de la clé'
    [IO.File]::ReadAllText($mdp) | & $gh secret set ANDROID_KEYSTORE_PASSWORD --repo $app.depot
    Verifie 'envoi du mot de passe'
    & $gh variable set ANDROID_CERT --repo $app.depot --body $empreinte
    Verifie "envoi de l'empreinte"
    "$($app.nom) : $empreinte"
}
Write-Host "`nEmpreintes, à recopier dans Catalog.kt :" -ForegroundColor Green
$empreintes
Write-Host "Gardez une copie de $(Join-Path $HOME '.tauri/android') (Bitwarden, clé USB) : sans elle, plus de mises à jour." -ForegroundColor Yellow
