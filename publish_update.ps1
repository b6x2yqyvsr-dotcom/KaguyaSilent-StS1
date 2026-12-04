param(
    [string]$Token = $env:GITHUB_TOKEN,
    [string]$Owner = 'b6x2yqyvsr-dotcom',
    [string]$Name = 'KaguyaSilent-StS1',
    [string]$RepoDir = 'D:\SlayTheSpire2_Mod_Extracts\KaguyaStS1',
    [string]$Message = 'Docs: drop asset-generation and verification sections from README'
)

$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
if (-not $Token) {
    foreach ($p in @((Join-Path $PSScriptRoot 'github_token.txt'), (Join-Path (Split-Path $PSScriptRoot -Parent) 'github_token.txt'))) {
        if (Test-Path $p) { $Token = (Get-Content $p -Raw).Trim(); break }
    }
}
if (-not $Token) { throw 'No token' }
$headers = @{ Authorization = "Bearer $Token"; Accept = 'application/vnd.github+json'; 'X-GitHub-Api-Version' = '2022-11-28'; 'User-Agent' = 'kaguya-publisher' }
$api = 'https://api.github.com'

$head = (Invoke-RestMethod -Uri "$api/repos/$Owner/$Name/git/ref/heads/main" -Headers $headers).object.sha
$baseTree = (Invoke-RestMethod -Uri "$api/repos/$Owner/$Name/git/commits/$head" -Headers $headers).tree.sha
Write-Host "head=$head"

$excludeDirs = @('libs', 'build', 'output', 'KaguyaSilent_assets', '.git')
$excludeExt = @('.jar', '.zip', '.pck', '.class', '.jsonl')
$tree = @()
$files = Get-ChildItem $RepoDir -Recurse -File | Where-Object {
    $rel = $_.FullName.Substring($RepoDir.Length + 1)
    $parts = $rel -split '\\'
    -not ($parts | Where-Object { $excludeDirs -contains $_ }) -and $excludeExt -notcontains $_.Extension.ToLower()
}
foreach ($file in $files) {
    $rel = $file.FullName.Substring($RepoDir.Length + 1).Replace('\', '/')
    $sha = (Invoke-RestMethod -Uri "$api/repos/$Owner/$Name/git/blobs" -Method Post -Headers $headers -Body (@{ content = [Convert]::ToBase64String([IO.File]::ReadAllBytes($file.FullName)); encoding = 'base64' } | ConvertTo-Json -Compress) -ContentType 'application/json').sha
    $tree += @{ path = $rel; mode = '100644'; type = 'blob'; sha = $sha }
    Write-Host "  $rel"
}
$newTree = Invoke-RestMethod -Uri "$api/repos/$Owner/$Name/git/trees" -Method Post -Headers $headers -Body (@{ base_tree = $baseTree; tree = $tree } | ConvertTo-Json -Depth 5 -Compress) -ContentType 'application/json'
$commit = Invoke-RestMethod -Uri "$api/repos/$Owner/$Name/git/commits" -Method Post -Headers $headers -Body (@{ message = $Message; tree = $newTree.sha; parents = @($head) } | ConvertTo-Json) -ContentType 'application/json'
Invoke-RestMethod -Uri "$api/repos/$Owner/$Name/git/refs/heads/main" -Method Patch -Headers $headers -Body (@{ sha = $commit.sha; force = $true } | ConvertTo-Json) -ContentType 'application/json' | Out-Null
Write-Host "Updated $Owner/$Name to $($commit.sha.Substring(0,10))"
