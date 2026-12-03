# MIA Local 0.9.2 - build + automatic USB install
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$Root = $PSScriptRoot
$BuildRoot = Join-Path $env:LOCALAPPDATA 'MIA-Hybrid-AutoBuild'
$ToolsRoot = Join-Path $BuildRoot 'tools'
$LogsRoot = Join-Path $BuildRoot 'logs'
$Downloads = Join-Path $env:USERPROFILE 'Downloads'
$SourceZip = Join-Path $Root 'MIA-Local-0.9.2-source.zip'
$MainLog = Join-Path $LogsRoot 'MIA-Local-0.9.2-build.log'
$SdkLog = Join-Path $LogsRoot 'android-sdk-manager.log'
New-Item -ItemType Directory -Force -Path $BuildRoot,$ToolsRoot,$LogsRoot,$Downloads | Out-Null

function Stage([string]$s) {
    Write-Host "`n============================================================" -ForegroundColor DarkCyan
    Write-Host $s -ForegroundColor Cyan
    Write-Host "============================================================" -ForegroundColor DarkCyan
}
function Run-Native([string]$Exe,[string[]]$ToolArgs,[string]$Log,[string]$Name) {
    $old = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        & $Exe @ToolArgs 2>&1 | Tee-Object -FilePath $Log -Append
        $code = $LASTEXITCODE
    } finally { $ErrorActionPreference = $old }
    if ($null -eq $code) { $code = 0 }
    if ($code -ne 0) { throw "$Name falhou (codigo $code). Log: $Log" }
}
function Download-Verified([string]$Url,[string]$Dest,[string]$Sha,[string]$Label) {
    $download = $true
    if (Test-Path -LiteralPath $Dest) {
        $hash = (Get-FileHash -LiteralPath $Dest -Algorithm SHA256).Hash.ToLowerInvariant()
        if ($hash -eq $Sha.ToLowerInvariant()) { $download = $false }
        else { Remove-Item -LiteralPath $Dest -Force }
    }
    if ($download) {
        Write-Host "Baixando $Label..." -ForegroundColor Yellow
        Invoke-WebRequest -Uri $Url -OutFile $Dest -UseBasicParsing
        $hash = (Get-FileHash -LiteralPath $Dest -Algorithm SHA256).Hash.ToLowerInvariant()
        if ($hash -ne $Sha.ToLowerInvariant()) {
            Remove-Item -LiteralPath $Dest -Force
            throw "SHA-256 invalido para $Label."
        }
    }
    Write-Host "$Label pronto e verificado." -ForegroundColor Green
}

try {
    Stage 'MIA LOCAL 0.9 — COMPILAR E INSTALAR'
    if (-not (Test-Path -LiteralPath $SourceZip)) { throw "Fonte nao encontrada: $SourceZip" }

    Stage '1/6 — Localizando JDK 17/21'
    $jdkCandidates = @()
    if ($env:JAVA_HOME -and (Split-Path $env:JAVA_HOME -Leaf) -match '^jdk-(17|21)([.-]|$)') {
        $jdkCandidates += $env:JAVA_HOME
    }
    if ($env:ProgramFiles) {
        $adoptium = Join-Path $env:ProgramFiles 'Eclipse Adoptium'
        if (Test-Path $adoptium) {
            $jdkCandidates += Get-ChildItem $adoptium -Directory -ErrorAction SilentlyContinue |
                Where-Object { $_.Name -match '^jdk-(17|21)' } | Sort-Object Name -Descending |
                ForEach-Object { $_.FullName }
        }
        $studioJbr = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'
        if (Test-Path $studioJbr) { $jdkCandidates += $studioJbr }
    }
    $jdkCandidates += @(
        'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot',
        'C:\Program Files\Java\jdk-17',
        'C:\Program Files\Java\jdk-21'
    )
    $javaHome = $null
    foreach ($candidate in $jdkCandidates) {
        $javaExe = Join-Path $candidate 'bin\java.exe'
        $javacExe = Join-Path $candidate 'bin\javac.exe'
        if ((Test-Path $javaExe) -and (Test-Path $javacExe)) {
            # java -version writes to STDERR. Capture it with Start-Process, not the
            # PowerShell native-command pipeline (which can treat STDERR as an error).
            $versionOut = Join-Path $env:TEMP ("mia-java-out-" + [guid]::NewGuid().ToString("N") + ".txt")
            $versionErr = Join-Path $env:TEMP ("mia-java-err-" + [guid]::NewGuid().ToString("N") + ".txt")
            try {
                $javaProcess = Start-Process -FilePath $javaExe -ArgumentList '-version' -NoNewWindow -Wait -PassThru `
                    -RedirectStandardOutput $versionOut -RedirectStandardError $versionErr
                $versionText = ""
                if (Test-Path $versionOut) { $versionText += Get-Content -LiteralPath $versionOut -Raw }
                if (Test-Path $versionErr) { $versionText += Get-Content -LiteralPath $versionErr -Raw }
                if (($javaProcess.ExitCode -eq 0) -and ($versionText -match 'version\s+"(17|21)(\.|")')) {
                    $javaHome = $candidate
                    break
                }
            }
            finally {
                Remove-Item -LiteralPath $versionOut,$versionErr -Force -ErrorAction SilentlyContinue
            }
        }
    }
    if (-not $javaHome) { throw 'JDK 17 ou 21 completo nao encontrado. Instale o Eclipse Temurin JDK 17.' }
    $env:JAVA_HOME = $javaHome
    $env:PATH = (Join-Path $javaHome 'bin') + ';' + $env:PATH
    Write-Host "JDK: $javaHome" -ForegroundColor Green

    Stage '2/6 — Preparando Android SDK'
    $sdk = $null
    foreach ($candidate in @($env:ANDROID_SDK_ROOT,$env:ANDROID_HOME,(Join-Path $env:LOCALAPPDATA 'Android\Sdk'))) {
        if ($candidate -and (Test-Path -LiteralPath $candidate)) { $sdk = $candidate; break }
    }
    if (-not $sdk) { $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
    New-Item -ItemType Directory -Force -Path $sdk | Out-Null
    $env:ANDROID_HOME = $sdk
    $env:ANDROID_SDK_ROOT = $sdk
    $sdkManager = Join-Path $sdk 'cmdline-tools\latest\bin\sdkmanager.bat'
    if (-not (Test-Path $sdkManager)) {
        $cmdZip = Join-Path $ToolsRoot 'commandlinetools-win-15859902_latest.zip'
        Download-Verified `
            'https://dl.google.com/android/repository/commandlinetools-win-15859902_latest.zip' `
            $cmdZip '90ae805d20434428bffcb699c290860f19bb5f66a67e6b330067e3de801fb04a' `
            'Android Command-line Tools'
        $tmp = Join-Path $ToolsRoot 'cmdline-tools-extract'
        if (Test-Path $tmp) { Remove-Item $tmp -Recurse -Force }
        Expand-Archive -LiteralPath $cmdZip -DestinationPath $tmp -Force
        $src = Join-Path $tmp 'cmdline-tools'
        $dst = Join-Path $sdk 'cmdline-tools\latest'
        New-Item -ItemType Directory -Force -Path (Split-Path $dst -Parent) | Out-Null
        if (Test-Path $dst) { Remove-Item $dst -Recurse -Force }
        Move-Item $src $dst
        $sdkManager = Join-Path $dst 'bin\sdkmanager.bat'
    }
    Write-Host 'Aceite apenas as licencas Android que voce concordar.' -ForegroundColor Yellow
    Run-Native -Exe $sdkManager -ToolArgs @("--sdk_root=$sdk",'--licenses') -Log $SdkLog -Name 'Licencas Android SDK'
    Run-Native -Exe $sdkManager -ToolArgs @("--sdk_root=$sdk",'platforms;android-36','build-tools;36.0.0','platform-tools') -Log $SdkLog -Name 'Pacotes Android SDK'
    $adb = Join-Path $sdk 'platform-tools\adb.exe'
    if (-not (Test-Path $adb)) { throw 'ADB nao foi instalado pelo Android SDK.' }

    Stage '3/6 — Preparando Gradle 8.13'
    $gradleZip = Join-Path $ToolsRoot 'gradle-8.13-bin.zip'
    Download-Verified 'https://services.gradle.org/distributions/gradle-8.13-bin.zip' `
        $gradleZip '20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78' 'Gradle 8.13'
    $gradleHome = Join-Path $ToolsRoot 'gradle-8.13'
    $gradle = Join-Path $gradleHome 'bin\gradle.bat'
    if (-not (Test-Path $gradle)) {
        if (Test-Path $gradleHome) { Remove-Item $gradleHome -Recurse -Force }
        Expand-Archive -LiteralPath $gradleZip -DestinationPath $ToolsRoot -Force
    }
    if (-not (Test-Path $gradle)) { throw 'Gradle nao foi extraido corretamente.' }

    Stage '4/6 — Extraindo e validando o projeto'
    $srcRoot = Join-Path $BuildRoot 'source-0.9.2'
    if (Test-Path $srcRoot) { Remove-Item $srcRoot -Recurse -Force }
    New-Item -ItemType Directory -Force -Path $srcRoot | Out-Null
    Expand-Archive -LiteralPath $SourceZip -DestinationPath $srcRoot -Force
    $project = Join-Path $srcRoot 'MIA-Local-0.9'
    if (-not (Test-Path (Join-Path $project 'app\build.gradle.kts'))) { throw 'Estrutura MIA-Local-0.9 invalida.' }
    $gradleText = Get-Content (Join-Path $project 'app\build.gradle.kts') -Raw
    if ($gradleText -notmatch 'minSdk\s*=\s*30') { throw 'O projeto nao esta configurado para Android 11/API 30.' }

    Stage '5/6 — Compilando APK'
    if (Test-Path $MainLog) { Remove-Item $MainLog -Force }
    Run-Native -Exe $gradle -ToolArgs @('-p',$project,'--no-daemon','--max-workers=2','--stacktrace','--console=plain','assembleDebug') -Log $MainLog -Name 'Gradle assembleDebug'
    $built = Join-Path $project 'app\build\outputs\apk\debug\app-debug.apk'
    if (-not (Test-Path $built)) { throw 'Gradle terminou sem gerar app-debug.apk.' }
    $finalApk = Join-Path $Downloads 'MIA-Local-0.9.2-debug.apk'
    Copy-Item $built $finalApk -Force
    $info = Get-Item $finalApk
    $sha = (Get-FileHash $finalApk -Algorithm SHA256).Hash
    Write-Host "APK gerado: $finalApk" -ForegroundColor Green
    Write-Host ("Tamanho: {0:N2} MB ({1} bytes)" -f ($info.Length/1MB),$info.Length)
    Write-Host "SHA-256: $sha"

    Stage '6/6 — Procurando celular para instalar'
    & $adb start-server | Out-Null
    $deviceLines = @(& $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\S' })
    $ready = @($deviceLines | Where-Object { $_ -match '^\S+\s+device$' })
    $unauth = @($deviceLines | Where-Object { $_ -match '^\S+\s+unauthorized$' })

    if ($ready.Count -eq 0 -and $unauth.Count -gt 0) {
        Write-Host 'O celular esta conectado, mas falta aceitar a autorizacao RSA na tela.' -ForegroundColor Yellow
        Read-Host 'Desbloqueie o celular, aceite a janela de depuracao USB e pressione Enter'
        $deviceLines = @(& $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\S' })
        $ready = @($deviceLines | Where-Object { $_ -match '^\S+\s+device$' })
    }

    if ($ready.Count -eq 1) {
        $serial = ($ready[0] -split '\s+')[0]
        Write-Host "Celular autorizado: $serial" -ForegroundColor Green
        Write-Host 'Instalando/atualizando sem desinstalar a versao atual...' -ForegroundColor Cyan
        & $adb -s $serial install -r $finalApk
        $installCode = $LASTEXITCODE
        if ($installCode -eq 0) {
            Write-Host 'INSTALACAO CONFIRMADA PELO ANDROID.' -ForegroundColor Green
        } else {
            Write-Host "ADB retornou codigo $installCode. APK continua salvo em Downloads." -ForegroundColor Red
            Write-Host 'Se aparecer INSTALL_FAILED_UPDATE_INCOMPATIBLE, a assinatura difere da instalada. Nao desinstale sem backup.'
        }
    } elseif ($ready.Count -gt 1) {
        Write-Host 'Mais de um aparelho autorizado. Por seguranca, nao instalei em nenhum.' -ForegroundColor Yellow
        Write-Host 'Desconecte os outros aparelhos e execute novamente.'
    } else {
        Write-Host 'Nenhum celular autorizado foi detectado. APK gerado, mas instalacao automatica foi pulada.' -ForegroundColor Yellow
        Write-Host 'Ative Depuracao USB, aceite a autorizacao e execute o script novamente.'
    }

    Write-Host "`nConcluido. Log: $MainLog" -ForegroundColor Green
    try { Start-Process explorer.exe $Downloads } catch {}
    exit 0
}
catch {
    Write-Host "`nFALHA: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host "Log: $MainLog" -ForegroundColor Yellow
    exit 1
}
