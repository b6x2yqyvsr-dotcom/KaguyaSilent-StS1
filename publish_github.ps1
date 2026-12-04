param(
    [string]$Token = $env:GITHUB_TOKEN,
    [string]$Owner = 'qbyoffice',
    [string]$Name = 'KaguyaSilent-StS1',
    [string]$RepoDir = 'D:\SlayTheSpire2_Mod_Extracts\KaguyaStS1',
    [string]$Description = 'Unofficial Slay the Spire 1 port of KaguyaSilentRavenSkin (code only; art assets not included)'
)

$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

if (-not $Token) {
    $candidates = @(
        (Join-Path $PSScriptRoot 'github_token.txt'),
        (Join-Path (Split-Path $PSScriptRoot -Parent) 'github_token.txt')
    )
    foreach ($path in $candidates) {
        if (Test-Path $path) { $Token = (Get-Content $path -Raw).Trim(); break }
    }
}
if (-not $Token) { throw 'No token. Pass -Token, set GITHUB_TOKEN, or drop github_token.txt next to this script.' }

$headers = @{
    Authorization          = "Bearer $Token"
    Accept                 = 'application/vnd.github+json'
    'X-GitHub-Api-Version' = '2022-11-28'
    'User-Agent'           = 'kaguya-publisher'
}
$api = 'https://api.github.com'

$me = Invoke-RestMethod -Uri "$api/user" -Headers $headers
Write-Host "Authenticated as $($me.login)"
if (-not $Owner) { $Owner = $me.login }

# Never commit build products, vendored jars or art assets.
$excludeDirs = @('libs', 'build', 'output', 'KaguyaSilent_assets', '.git')
$excludeExt = @('.jar', '.zip', '.pck', '.class', '.jsonl')
$files = Get-ChildItem $RepoDir -Recurse -File | Where-Object {
    $rel = $_.FullName.Substring($RepoDir.Length + 1)
    $parts = $rel -split '\\'
    -not ($parts | Where-Object { $excludeDirs -contains $_ }) -and
    $excludeExt -notcontains $_.Extension.ToLower()
}
Write-Host "Files to publish: $($files.Count)"

# 1. Repository
$repoUrl = "$api/repos/$Owner/$Name"
$repo = $null
try {
    $repo = Invoke-RestMethod -Uri $repoUrl -Headers $headers
    Write-Host "Repository exists: $($repo.full_name)"
} catch {
    if ($_.Exception.Response.StatusCode.value__ -ne 404) { throw }
    $body = @{ name = $Name; description = $Description; private = $false; has_issues = $true } | ConvertTo-Json
    $repo = Invoke-RestMethod -Uri "$api/user/repos" -Method Post -Headers $headers -Body $body -ContentType 'application/json'
    Write-Host "Created repository: $($repo.full_name)"
}

# 2. Ensure the repository has a first commit (the Git Data API refuses an empty repo).
$headSha = $null
try {
    $ref = Invoke-RestMethod -Uri "$api/repos/$Owner/$Name/git/ref/heads/main" -Headers $headers
    $headSha = $ref.object.sha
    Write-Host "Existing head: $headSha"
} catch {
    $seed = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("# $Name`n`nInitialising.`n"))
    $seedBody = @{ message = 'Initialise repository'; content = $seed; branch = 'main' } | ConvertTo-Json
    $created = Invoke-RestMethod -Uri "$api/repos/$Owner/$Name/contents/README.md" -Method Put -Headers $headers -Body $seedBody -ContentType 'application/json'
    $headSha = $created.commit.sha
    Write-Host "Seeded initial commit: $headSha"
}

# 3. Blobs
$tree = @()
foreach ($file in $files) {
    $rel = $file.FullName.Substring($RepoDir.Length + 1).Replace('\', '/')
    $content = [Convert]::ToBase64String([IO.File]::ReadAllBytes($file.FullName))
    $body = @{ content = $content; encoding = 'base64' } | ConvertTo-Json -Compress
    $blob = Invoke-RestMethod -Uri "$api/repos/$Owner/$Name/git/blobs" -Method Post -Headers $headers -Body $body -ContentType 'application/json'
    $tree += @{ path = $rel; mode = '100644'; type = 'blob'; sha = $blob.sha }
    Write-Host "  blob $rel"
}

# 4. Tree + commit
$treeBody = @{ base_tree = $headSha; tree = $tree } | ConvertTo-Json -Depth 5 -Compress
$baseTree = (Invoke-RestMethod -Uri "$api/repos/$Owner/$Name/git/commits/$headSha" -Headers $headers).tree.sha
$treeBody = @{ base_tree = $baseTree; tree = $tree } | ConvertTo-Json -Depth 5 -Compress
$newTree = Invoke-RestMethod -Uri "$api/repos/$Owner/$Name/git/trees" -Method Post -Headers $headers -Body $treeBody -ContentType 'application/json'
$commitBody = @{
    message = "Import: Kaguya Silent STS1 port (code + bake tooling)"
    tree    = $newTree.sha
    parents = @($headSha)
} | ConvertTo-Json
$commit = Invoke-RestMethod -Uri "$api/repos/$Owner/$Name/git/commits" -Method Post -Headers $headers -Body $commitBody -ContentType 'application/json'

# 5. Point main at the new commit
$refBody = @{ sha = $commit.sha; force = $true } | ConvertTo-Json
Invoke-RestMethod -Uri "$api/repos/$Owner/$Name/git/refs/heads/main" -Method Patch -Headers $headers -Body $refBody -ContentType 'application/json' | Out-Null

$default = @{ default_branch = 'main' } | ConvertTo-Json
Invoke-RestMethod -Uri "$api/repos/$Owner/$Name" -Method Patch -Headers $headers -Body $default -ContentType 'application/json' | Out-Null
Write-Host "Published: $($repo.html_url)"
