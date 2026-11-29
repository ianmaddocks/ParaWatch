# Run once. Creates the app's signing key on this PC and gives GitHub a copy as repository secrets,
# so that builds from GitHub and from this PC install over each other.
$ErrorActionPreference = 'Stop'
$repo = 'ianmaddocks/ParaWatch'
$dir = Join-Path $HOME 'AndroidTools\parawatch-signing'
$key = Join-Path $dir 'parawatch.p12'
$passFile = Join-Path $dir 'password.txt'

if (-not (Test-Path $key)) {
    New-Item -ItemType Directory -Force $dir | Out-Null
    $bytes = New-Object byte[] 24
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $env:PW = [Convert]::ToBase64String($bytes)
    $keytool = Join-Path (Get-Item "$HOME\AndroidTools\jdk-17*").FullName 'bin\keytool.exe'
    & $keytool -genkeypair -keystore $key -storetype PKCS12 -storepass:env PW -alias parawatch `
        -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=ParaWatch'
    if ($LASTEXITCODE -ne 0) { throw 'Could not create the key' }
    [IO.File]::WriteAllText($passFile, $env:PW)
    Remove-Item Env:PW
}

gh secret set PARAWATCH_KEYSTORE_B64 -R $repo --body ([Convert]::ToBase64String([IO.File]::ReadAllBytes($key)))
if ($LASTEXITCODE -ne 0) { throw 'Could not store the key on GitHub' }
gh secret set PARAWATCH_KEY_PASSWORD -R $repo --body ([IO.File]::ReadAllText($passFile))
if ($LASTEXITCODE -ne 0) { throw 'Could not store the password on GitHub' }
Write-Host "Done. Back up the folder $dir somewhere safe."
