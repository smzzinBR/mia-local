from pathlib import Path
import re, sys
ROOT = Path(__file__).resolve().parents[1]
gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
manifest = (ROOT / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
ui = (ROOT / "app/src/main/java/com/mia/hybrid/ui/MiaRoot.kt").read_text(encoding="utf-8")
runtime = (ROOT / "app/src/main/java/com/mia/hybrid/runtime/LocalRuntimeFactory.kt").read_text(encoding="utf-8")
builder = ROOT / "MIA-AutoBuild-Install.ps1"
checks = [
    ("Android 11 minimum (API 30)", bool(re.search(r"minSdk\s*=\s*30\b", gradle))),
    ("Version code 11", bool(re.search(r"versionCode\s*=\s*11\b", gradle))),
    ("Version name 0.9.2", 'versionName = "0.9.2"' in gradle),
    ("Compile SDK 36", bool(re.search(r"compileSdk\s*=\s*36\b", gradle))),
    ("Single APK ABI splits disabled", bool(re.search(r"splits\s*\{\s*abi\s*\{\s*isEnable\s*=\s*false", gradle, re.S))),
    ("Launcher activity exported", 'android:exported="true"' in manifest and 'android.intent.action.MAIN' in manifest),
    ("Build + install script exists", builder.is_file()),
    ("USB ADB install command exists", builder.is_file() and 'install -r $finalApk' in builder.read_text(encoding="utf-8-sig")),
    ("No automatic uninstall", builder.is_file() and 'adb uninstall' not in builder.read_text(encoding="utf-8-sig")),
    ("No Gateway/OpenAI/GPT API in app UI", not re.search(r"GatewayClient|MIA Online|OpenAI|GPT API|Gateway", ui, re.I)),
    ("Local runtime tuned", "contextSize = 1536" in runtime and "maxTokens = 256" in runtime),
    ("Gateway client removed", not (ROOT/"app/src/main/java/com/mia/hybrid/data/GatewayClient.kt").exists()),
    ("Official cover and animated intro", "R.drawable.mia_cover" in ui and "AnimatedVisibility" in ui),
    ("SM Web Solutions credits", "SM Web Solutions" in ui),
    ("Settings include privacy and theme preferences", "theme_mode" in ui and "PRIVACIDADE" in ui),
    ("Avatar layout uses reserved row space", "Modifier.size(76.dp)" in ui and "verticalAlignment = Alignment.CenterVertically" in ui),
    ("Model loading shows progress and detailed errors", "loadingModelId" in ui and "error.javaClass.simpleName" in ui),
    ("Model loading uses a less restrictive RAM preflight", "modelBytes * 0.45" in ui and "384L * 1024L * 1024L" in ui),
]
failed = 0
for name, ok in checks:
    print(f"{'[OK]' if ok else '[FALHOU]'} {name}")
    failed += not ok
print(f"\n{len(checks)-failed}/{len(checks)} verificacoes passaram.")
sys.exit(1 if failed else 0)
