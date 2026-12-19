<#
.SYNOPSIS
  用 GitHub REST API 发布 IX 的 Release（不依赖 gh CLI）。

.DESCRIPTION
  做四件事：
    1. 校验四个二进制与 SHA256SUMS.txt 一致（防止传错文件）
    2. 创建 tag / Release，正文取自 RELEASE_NOTES.md
    3. 上传 ix-host-1.1.0.apk 和三个插件 zip
    4. 打印 Release 地址

  需要Personal Access Token，权限见下方说明。脚本不保存 token。

.EXAMPLE
  $env:GITHUB_TOKEN = "ghp_..."
  .\publish-release.ps1

.EXAMPLE
  .\publish-release.ps1 -DryRun          # 只做前置检查，不真的发布
  .\publish-release.ps1 -Draft           # 先发成草稿，网页上确认后再 Publish
  .\publish-release.ps1 -Replace         # 同 tag 已有 Release 时，删掉旧的重建
#>
[CmdletBinding()]
param(
    [string] $Tag       = 'v1.1.0',
    [string] $Title     = 'IX 1.1.0 —— 宿主 + 三个插件',
    [string] $NotesFile = 'RELEASE_NOTES.md',
    [string[]] $Files   = @(
        'ix-host-1.1.0.apk',
        'secretary-2.3.0.zip',
        'zhiwei-0.51.0.zip',
        'xianyu-1.1.3.zip'
    ),
    [switch] $Draft,
    [switch] $Replace,
    [switch] $DryRun
)

$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$Owner = 'Z-Shadow-bot'
$Repo  = 'IX_A-BYOK-Plugin-Hub'
$Dir   = $PSScriptRoot

# ---------- 1. 前置检查：文件存在 + 摘要匹配 ----------
$sumsPath = Join-Path $Dir 'SHA256SUMS.txt'
$expected = @{}
foreach ($line in (Get-Content -LiteralPath $sumsPath -Encoding UTF8)) {
    if ($line -match '^\s*([0-9a-fA-F]{64})\s+\*?(.+?)\s*$') {
        $expected[$Matches[2]] = $Matches[1].ToLowerInvariant()
    }
}

foreach ($name in $Files) {
    $path = Join-Path $Dir $name
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) {
        throw "缺少文件：$path"
    }
    $actual = (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($expected.ContainsKey($name) -and $expected[$name] -ne $actual) {
        throw "摘要不匹配：$name`n  期望 $($expected[$name])`n  实际 $actual`n请用仓库里的最新文件重传。"
    }
    $size = [math]::Round((Get-Item -LiteralPath $path).Length / 1MB, 2)
    Write-Host ("  OK  {0,-24} {1,8} MB  sha256={2}" -f $name, $size, $actual.Substring(0, 12))
}

$notesPath = Join-Path $Dir $NotesFile
if (-not (Test-Path -LiteralPath $notesPath -PathType Leaf)) {
    throw "缺少 Release 说明文件：$notesPath"
}
# 用 UTF8 字节传，避免 Windows PowerShell 5.1 把中文正文发成乱码
$bodyText = Get-Content -LiteralPath $notesPath -Raw -Encoding UTF8

if ($DryRun) {
    Write-Host "`n[ DryRun ] 前置检查通过，未做任何网络写操作。 tag=$Tag"
    return
}

# ---------- 2. Token ----------
$token = $env:GITHUB_TOKEN
if ([string]::IsNullOrWhiteSpace($token)) {
    throw @'
未设置 token。先设置环境变量（只当前窗口有效，不会写进磁盘）：
  $env:GITHUB_TOKEN = "你的token"

token 怎么来：GitHub 右上角头像 → Settings → Developer settings
→ Personal access tokens → Tokens (classic) → Generate new token
勾选 repo（公开仓库勾 public_repo 也可以），生成后复制。

细粒度 token（Beta）也行：Repository permissions → Contents: Read and write。
'@
}

$headers = @{
    'Accept'               = 'application/vnd.github+json'
    'Authorization'        = "Bearer $token"
    'User-Agent'           = 'IX-Release-Publisher'
    'X-GitHub-Api-Version' = '2022-11-28'
}

$api = "https://api.github.com/repos/$Owner/$Repo"

# ---------- 3. 同 tag 已存在时处理 ----------
try {
    $old = Invoke-RestMethod -Method Get -Uri "$api/releases/tags/$Tag" `
                             -Headers $headers -ErrorAction Stop
    if (-not $Replace) {
        throw "tag $Tag 已经有 Release：$($old.html_url)`n如要重建请加 -Replace，或换一个 -Tag。"
    }
    Write-Host "`n删除旧 Release：$($old.html_url)"
    Invoke-RestMethod -Method Delete -Uri "$api/releases/$($old.id)" `
                      -Headers $headers -ErrorAction Stop | Out-Null
} catch {
    # 404 = 没有同 tag 的 Release，这是正常情况
    if ($_.Exception.Message -notmatch 'NotFound|404') { throw }
}

# ---------- 4. 创建 Release ----------
$payload = @{
    tag_name    = $Tag
    name        = $Title
    body        = $bodyText
    draft       = [bool] $Draft
    prerelease  = $false
} | ConvertTo-Json -Depth 4

Write-Host "`n创建 Release $Tag ..."
$release = Invoke-RestMethod -Method Post -Uri "$api/releases" -Headers $headers `
                              -ContentType 'application/json; charset=utf-8' `
                              -Body ([Text.Encoding]::UTF8.GetBytes($payload)) `
                              -ErrorAction Stop

# upload_url 带 {?name,label} 模板，去掉模板部分
$uploadUrl = ($release.upload_url -split '\{')[0]

# ---------- 5. 上传四个文件 ----------
foreach ($name in $Files) {
    $path = Join-Path $Dir $name
    $bytes = [IO.File]::ReadAllBytes($path)
    Write-Host ("  上传 {0} ..." -f $name)
    Invoke-RestMethod -Method Post -Uri "$uploadUrl`?name=$name" `
                      -Headers $headers -ContentType 'application/octet-stream' `
                      -Body $bytes -ErrorAction Stop | Out-Null
}

Write-Host "`n完成：$($release.html_url)"
if ($Draft) {
    Write-Host '当前是草稿，确认无误后到网页上点 Publish release。'
}
