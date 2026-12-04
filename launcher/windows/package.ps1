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
    $inputDir = New-Item -Path (Join-Path $work 'input') -ItemType Directory
    $runtime = Join-Path $work 'runtime'
    $images = Join-Path $work 'images'
    Copy-Item -LiteralPath $jar -Destination $inputDir.FullName
    $modules = 'java.se,jdk.accessibility,jdk.charsets,jdk.crypto.ec,jdk.crypto.mscapi,jdk.jfr,jdk.management,jdk.management.jfr,jdk.naming.dns,jdk.net,jdk.unsupported,jdk.zipfs'
    jlink --add-modules $modules --strip-debug --no-header-files --no-man-pages --compress zip-6 --output $runtime
    jpackage --type app-image --name Nina --app-version $version --input $inputDir.FullName `
        --main-jar Nina.jar --runtime-image $runtime --dest $images
    & $iscc "/DNinaVersion=$version" "/DPackageDir=$output" "/DAppImage=$(Join-Path $images 'Nina')" `
        (Join-Path $PSScriptRoot 'Nina.iss')
} finally {
    Remove-Item -LiteralPath $work -Recurse -Force
}
