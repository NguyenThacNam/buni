# Trien khai backend + giao dien InoLink len VPS (lms.inolink.vn). Chay tren may Windows:
#   powershell -ExecutionPolicy Bypass -File E:\BkCr\BKAP-Courses-FE\trien-khai\backend\trien-khai.ps1
#
# Cac buoc: kiem code da commit -> build giao dien -> dong jar -> kiem jar khong chua bi mat
#           -> chep len VPS -> thay jar (giu ban cu de lui) -> khoi dong lai -> kiem tra.
# VPS phai da chay cai-dat-vps.sh mot lan.
# (File giu chu khong dau: PowerShell 5.1 doc sai tieng Viet trong script khong co BOM.)

param(
    [string]$May = "adino@103.200.23.34",
    [switch]$ChoPhepChuaCommit   # chi dung khi thu nghiem; ban chay that nen luon tu commit
)
$ErrorActionPreference = "Stop"
$Goc = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)   # goc repo BKAP-Courses-FE
$Fe  = Join-Path $Goc "project\bkap-ai-courses"
$Be  = Join-Path $Goc "project\BKAP-Courses"

function Buoc($s) { Write-Host ""; Write-Host "== $s ==" -ForegroundColor Cyan }

Buoc "1. Code da commit chua"
$chua = git -C $Goc status --porcelain
if ($chua -and -not $ChoPhepChuaCommit) {
    $chua | Select-Object -First 15 | ForEach-Object { Write-Host "  $_" }
    throw "Con thay doi chua commit. Commit truoc de jar tren may chu luon khop voi mot commit trong git."
}
$Commit = (git -C $Goc log -1 --format="%h %ad %s" --date=short)
if ($chua) { $Commit = "$Commit (+ thay doi CHUA commit)" }
Write-Host "  Ban se trien khai: $Commit"

Buoc "2. Build giao dien vao backend"
Push-Location $Fe
try { npm run build:be; if ($LASTEXITCODE) { throw "npm run build:be loi" } } finally { Pop-Location }

Buoc "3. Dong jar"
Push-Location $Be
try { .\mvnw.cmd -o -q clean package -DskipTests; if ($LASTEXITCODE) { throw "mvnw package loi" } } finally { Pop-Location }
$Jar = Get-ChildItem (Join-Path $Be "target\*.jar") | Where-Object { $_.Name -notlike "*plain*" } | Select-Object -First 1
if (-not $Jar) { throw "Khong thay file jar trong target\" }
Write-Host ("  {0}  {1:N1} MB" -f $Jar.Name, ($Jar.Length / 1MB))

Buoc "4. Kiem jar"
$dsFile = tar -tf $Jar.FullName
if ($dsFile -match "secrets\.properties$") { throw "Jar CHUA secrets.properties -> dung, khong chep len may chu." }
if (-not ($dsFile -match "BOOT-INF/classes/static/index\.html")) { throw "Jar thieu giao dien (static/index.html) -> build:be co chay khong?" }
Write-Host "  Khong co bi mat trong jar, co du giao dien."

Buoc "5. Chep len VPS"
$tam = Join-Path $env:TEMP "backend.commit"
Set-Content -Path $tam -Value $Commit -Encoding ascii
scp $Jar.FullName "${May}:~/backend-moi.jar"
scp $tam "${May}:~/backend.commit"
if ($LASTEXITCODE) { throw "scp loi" }

Buoc "6. Thay jar, khoi dong lai, kiem tra (VPS se hoi mat khau sudo)"
$lenh = @'
set -e
sudo cp -p /opt/inolink/backend.jar /opt/inolink/backend.jar.cu 2>/dev/null || true
sudo install -m 644 -o root -g root ~/backend-moi.jar /opt/inolink/backend.jar
sudo install -m 644 -o root -g root ~/backend.commit /opt/inolink/backend.commit
rm -f ~/backend-moi.jar ~/backend.commit
sudo systemctl restart inolink-backend
printf "  Cho backend khoi dong"
for i in $(seq 1 45); do
  c=$(curl -s -o /dev/null -w "%{http_code}" http://127.0.0.1:8080/api/v1/courses || true)
  [ "$c" = "200" ] && break
  printf "."; sleep 2
done; echo
printf "  Dich vu: %s | API noi bo: %s | https://lms.inolink.vn: %s\n" \
  "$(systemctl is-active inolink-backend)" "$c" "$(curl -s -o /dev/null -w '%{http_code}' https://lms.inolink.vn/)"
echo "  Dang chay: $(cat /opt/inolink/backend.commit)"
if [ "$c" != "200" ]; then
  echo "  !! Backend chua len. 40 dong nhat ky cuoi:"
  sudo journalctl -u inolink-backend -n 40 --no-pager
  echo "  Lui ve ban cu: sudo cp /opt/inolink/backend.jar.cu /opt/inolink/backend.jar && sudo systemctl restart inolink-backend"
  exit 1
fi
'@
ssh -t $May ($lenh -replace "`r", "")
if ($LASTEXITCODE) { throw "Trien khai tren VPS loi, xem nhat ky phia tren" }
Write-Host ""; Write-Host "XONG: $Commit" -ForegroundColor Green
