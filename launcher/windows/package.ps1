param([string]$ExpectedVersion)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true

$output = (Resolve-Path (Join-Path $PSScriptRoot '../../build/launcher')).Path
$jar = Join-Path $output 'Nina.jar'
$archive = [System.IO.Compression.ZipFile]::OpenRead($jar)
try {
    $reader = [System.IO.StreamReader]::new($archive.GetEntry('version.properties').Open())
    try {
        $versionLine = $reader.ReadToEnd() -split '\r?\n' | Where-Object { $_ -like 'nina=*' }
    } finally {
        $reader.Dispose()
    }
} finally {
    $archive.Dispose()
}
if ($versionLine -notmatch '^nina=((?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*))$') {
    throw 'Nina.jar does not contain a valid version.'
}
$version = $Matches[1]
if ($ExpectedVersion -and $version -ne $ExpectedVersion) {
    throw "Nina.jar has version $version, expected $ExpectedVersion."
}

$compiler = Get-Command ISCC.exe -ErrorAction SilentlyContinue
$iscc = if ($compiler) { $compiler.Source } else {
    Join-Path ${env:ProgramFiles(x86)} 'Inno Setup 6/ISCC.exe'
}
$work = [System.IO.Directory]::CreateTempSubdirectory('nina-package-').FullName
try {
    $app = New-Item -Path (Join-Path $work 'app') -ItemType Directory
    Copy-Item -LiteralPath $jar -Destination $app.FullName
    g++.exe -std=c++20 -O2 -s -static -municode -mwindows -finput-charset=UTF-8 `
        (Join-Path $PSScriptRoot 'NinaLauncher.cpp') -o (Join-Path $work 'Nina.exe') -lshell32 -luser32
    & $iscc "/DNinaVersion=$version" "/DPackageDir=$output" "/DAppImage=$work" `
        (Join-Path $PSScriptRoot 'Nina.iss')
} finally {
    Remove-Item -LiteralPath $work -Recurse -Force
}
