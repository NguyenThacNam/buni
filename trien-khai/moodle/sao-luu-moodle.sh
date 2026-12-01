#!/bin/bash
# Sao lưu Moodle InoLink lên Google Drive, mã hóa qua rclone crypt (remote "gdrive-mahoa").
# Trên Drive: thư mục inolink-linux-backup. Tên thư mục đọc được (directory_name_encryption=false) để phân biệt
# với sao lưu của web khác (thư mục InoLink-backup); tên tệp và nội dung vẫn mã hóa.
# Mỗi hệ thống trên VPS một thư mục con: moodle/ (script này), sau này aiot/, stem3d/.
# Cài trên VPS ở /usr/local/sbin/inolink-saoluu; cron chạy lúc 02:00 (/etc/cron.d/inolink-saoluu).
# Khôi phục: xem trien-khai/moodle/KHOI-PHUC.md
#
# Trên Drive (gdrive-mahoa:moodle/):
#   hang-ngay/<ngày>/   CSDL + cấu hình + moodledata trừ filedir. Giữ 7 ngày.
#   hang-tuan/<ngày>/   bản Chủ nhật. Giữ 4 tuần.
#   filedir/            tệp tải lên (filedir), đồng bộ dần, mỗi đêm chỉ đẩy tệp mới.
#   filedir-da-xoa/<ngày>/  tệp bị xóa khỏi Moodle hôm đó. Giữ 30 ngày, phòng xóa nhầm.
set -euo pipefail
export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin

exec 9>/run/inolink-saoluu.lock
flock -n 9 || { echo "$(date '+%F %T') Dang co ban sao luu khac chay -> bo qua"; exit 1; }

NGAY=$(date +%F)
THU=$(date +%u)               # 7 = Chủ nhật
TAM=/var/backups/inolink/$NGAY
DICH=gdrive-mahoa:moodle
TRANGTHAI=/var/lib/inolink-saoluu
RC="rclone --config /root/.config/rclone/rclone.conf"

ghi() { echo "$(date '+%F %T') $*"; }
loi() {
    ghi "LOI: $*"
    echo "$(date '+%F %T') $*" > $TRANGTHAI/loi-cuoi
    exit 1
}
trap 'loi "dung o dong $LINENO"' ERR

mkdir -p $TAM $TRANGTHAI
chmod 700 /var/backups/inolink
ghi "== Bat dau sao luu $NGAY =="

# 1. CSDL: pg_dump chụp một trạng thái nhất quán dù Moodle đang chạy.
runuser -u postgres -- pg_dump -Fc -Z 6 moodle > $TAM/moodle-db.dump
ghi "CSDL: $(du -h $TAM/moodle-db.dump | cut -f1)"

# 2. Cấu hình và bí mật. Đi cùng bản sao lưu đã mã hóa, nên mang theo /root/inolink (mật khẩu CSDL, token backend).
tar -C / -czf $TAM/cau-hinh.tar.gz --ignore-failed-read \
    var/www/moodle/config.php root/inolink \
    etc/nginx/sites-available/moodle.inolink.vn \
    etc/php/8.3/fpm/conf.d/99-moodle.ini etc/php/8.3/cli/conf.d/99-moodle.ini \
    etc/cron.d/moodle etc/cron.d/inolink-saoluu usr/local/sbin/inolink-saoluu \
    etc/apt/sources.list.d/pgdg.sources \
    etc/inolink etc/systemd/system/inolink-backend.service etc/nginx/sites-available/lms.inolink.vn \
    opt/inolink/backend.commit \
    2>/dev/null || true
# Backend: không sao lưu jar (build lại được từ git); backend.commit ghi jar đang chạy là commit nào.
{
    echo "moodle:     $(git -C /var/www/moodle log -1 --format='%H %ad' --date=short)"
    grep '^\$release' /var/www/moodle/public/version.php
    for p in /var/www/moodle/public/auth/userkey /var/www/moodle/public/mod/attendance; do
        echo "$p: $(git -C $p log -1 --format='%H %ad' --date=short)"
    done
    psql --version
    php -v | head -1
} > $TAM/phien-ban.txt
ghi "Cau hinh + phien ban: xong"

# 3. moodledata trừ filedir và những thứ Moodle tự tạo lại được (bộ đệm, tệp tạm, phiên đăng nhập).
tar -C /var/moodledata -czf $TAM/moodledata-khac.tar.gz \
    --exclude=./filedir --exclude=./cache --exclude=./localcache --exclude=./temp \
    --exclude=./sessions --exclude=./trashdir --exclude=./lock .
ghi "moodledata (tru filedir): $(du -h $TAM/moodledata-khac.tar.gz | cut -f1)"

# 4. Đẩy lên Drive.
$RC copy $TAM $DICH/hang-ngay/$NGAY
[ "$THU" = 7 ] && $RC copy $TAM $DICH/hang-tuan/$NGAY && ghi "Ban hang tuan: xong"
# Tệp trong filedir đặt tên theo nội dung và không bao giờ bị sửa, nên đồng bộ dần là đủ,
# moodledata lớn cỡ nào thì mỗi đêm cũng chỉ đẩy phần mới.
# Tệp bị xóa khỏi Moodle được dời sang filedir-da-xoa, không mất ngay.
$RC sync /var/moodledata/filedir $DICH/filedir --backup-dir $DICH/filedir-da-xoa/$NGAY
ghi "Day len Drive: xong"

# 5. Dọn bản cũ theo NGÀY TRONG TÊN THƯ MỤC. Không dựa vào ngày sửa của tệp:
#    tệp dời sang filedir-da-xoa giữ nguyên ngày sửa cũ, dọn theo đó sẽ xóa nhầm ngay.
don_cu() {   # don_cu <thư mục> <số ngày giữ>
    local han
    han=$(date -d "-$2 days" +%F)
    # Thư mục chưa có (chưa tới Chủ nhật đầu tiên, chưa ai xóa tệp) thì lsf báo lỗi "không tìm thấy".
    # Không có gì để dọn không phải là sự cố: nuốt lỗi đó, kẻo set -e + pipefail dừng cả bản sao lưu
    # trước khi kịp ghi nhận thành công.
    { $RC lsf --dirs-only "$1" 2>/dev/null || true; } | tr -d / | while read -r d; do
        if [[ "$d" < "$han" ]]; then
            $RC purge "$1/$d" && ghi "Xoa ban cu: $1/$d"
        fi
    done
}
don_cu $DICH/hang-ngay 7
don_cu $DICH/hang-tuan 28
don_cu $DICH/filedir-da-xoa 30

# 6. Trên VPS chỉ giữ 2 ngày gần nhất (khôi phục nhanh khi Moodle hỏng mà VPS còn sống).
find /var/backups/inolink -mindepth 1 -maxdepth 1 -type d -mtime +1 -exec rm -rf {} +

date '+%F %T' > $TRANGTHAI/thanh-cong-cuoi
rm -f $TRANGTHAI/loi-cuoi
ghi "Dung luong Drive: $($RC about gdrive: 2>/dev/null | tr -s ' \n' ' ' || echo 'khong doc duoc')"
ghi "== Xong =="
