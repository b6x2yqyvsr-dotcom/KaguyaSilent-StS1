$ErrorActionPreference='Stop'
$py='C:\Users\pooi1\.dsh\dsh-runtimes\dsh-primary-runtime\dependencies\python\python.exe'
$src='D:\SlayTheSpire2_Mod_Extracts\KaguyaSrc'
$stage='D:\SlayTheSpire2_Mod_Extracts\KaguyaPort\stage042'
New-Item -ItemType Directory -Force $stage | Out-Null
function One($folder,$pattern) {
    $hits=@(Get-ChildItem -LiteralPath $folder -File -Filter $pattern)
    if($hits.Count -ne 1){throw "$pattern matched $($hits.Count)"}; $hits[0].FullName
}
function Build($target,$skel,$atlas,$page,$fps,$clips,$scale,$dx,$skip) {
    $dump=Join-Path $stage ($target.Replace('/','_')+'.jsonl')
    node dump_animation_frames.mjs (One "$src\extract" "*$skel*.spskel") (One "$src\clean" "*$atlas*.atlas") $dump $fps $clips
    if($LASTEXITCODE -ne 0){throw "Export failed: $target"}
    $density = if ($target.StartsWith('rest')) { 0.5 } else { 1 }
    & $py build_rig_v3.py $dump x (One "$src\pages" "$page*.png") (Join-Path $stage $target) $scale 1 $dx $skip 1 4 $density
    if($LASTEXITCODE -ne 0){throw "Bake failed: $target"}
}
$battle='idle_loop,attack,attack_sovereign,cast,hurt,die,low_health_loop,shiv'
Build characters/theSilent/idle 9696544941 77f41314 672d765b 24 $battle 0.30 25 yyyyyy
Build characters/theSilent/idle_r18 661aa42535 9bf1caa9 661a57e5 24 $battle 0.30 25 yyyyyy
Build characters/theSilent/idle_neko f6ff8363fc c1f3ff50 8e7e48a1 24 $battle 0.30 25 yyyyyy
Build characters/theSilent/idle_r18neko 4d6da8f969 d1a96272 da2be9d1 24 $battle 0.30 25 yyyyyy
Build merchant 895c0035a3 06eb9a16 1c587f35 24 relaxed_loop 0.48 0 yyyyyy
Build merchant_r18 0da792db8c cbc85e73 aa8d1542 24 relaxed_loop 0.48 0 yyyyyy
Build merchant_neko 9a22e94816 54cf6456 1f23069c 24 relaxed_loop 0.48 0 yyyyyy
Build merchant_r18_neko 015d6ceb 3d9b14dc 50d0e742 24 relaxed_loop 0.48 0 yyyyyy
$rest='overgrowth_loop,hive_loop,glory_loop'
Build rest 702f555a 0493fff6 f15d49f1 24 $rest 0.75 0 yyyyyy
Build rest_r18 a3e55fde 53f17470 b9715e9e 24 $rest 0.75 0 yyyyyy
