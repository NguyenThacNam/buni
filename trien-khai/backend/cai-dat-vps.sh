#!/bin/bash
# Cài môi trường chạy backend InoLink trên VPS, chạy MỘT lần (chạy lại vẫn an toàn: thứ gì có rồi thì giữ).
#   sudo bash cai-dat-vps.sh
# Sau đó mỗi lần cập nhật code: chạy trien-khai.ps1 trên máy Windows.
#
# Kết quả:
#   /opt/inolink/backend.jar             jar (do trien-khai.ps1 chép lên)
#   /etc/inolink/backend.properties      bí mật + cấu hình riêng máy chủ (KHÔNG nằm trong jar, KHÔNG lên git)
#   /var/lib/inolink/                    thư mục làm việc, ảnh tải lên
#   dịch vụ systemd inolink-backend      chạy bằng tài khoản inolink, chỉ nghe 127.0.0.1:8080
#   Nginx lms.inolink.vn                 HTTPS, chuyển tiếp vào 127.0.0.1:8080
set -euo pipefail
TEN_MIEN=lms.inolink.vn
CFG=/etc/inolink/backend.properties

echo "== 0. Trang thai 2 web dang chay (so sanh sau) =="
for d in aiot.inolink.vn stem3d.inolink.vn moodle.inolink.vn; do
    printf "  %-20s HTTP %s\n" $d "$(curl -s -o /dev/null -w %{http_code} https://$d/)"
done

echo "== 1. Java 21 (ban chi de chay) =="
command -v java >/dev/null || DEBIAN_FRONTEND=noninteractive apt-get install -y -qq openjdk-21-jre-headless >/dev/null
java -version 2>&1 | head -1

echo "== 2. Tai khoan + thu muc =="
id inolink >/dev/null 2>&1 || useradd --system --home-dir /var/lib/inolink --shell /usr/sbin/nologin inolink
install -d -m 755 -o root -g root /opt/inolink
install -d -m 750 -o inolink -g inolink /var/lib/inolink /var/lib/inolink/uploads
install -d -m 750 -o root -g inolink /etc/inolink

echo "== 3. Bi mat + cau hinh rieng may chu =="
if [ -f $CFG ]; then
    echo "  $CFG da co -> giu nguyen"
else
    [ -s /root/inolink/moodle-backend.token ] || { echo "  THIEU /root/inolink/moodle-backend.token (buoc 6 cai Moodle)"; exit 1; }
    umask 027
    cat > $CFG <<EOF
# Cau hinh rieng may chu cho backend InoLink. De len application.properties trong jar.
# Tao boi trien-khai/backend/cai-dat-vps.sh. KHONG chep file nay di dau, KHONG dua len git.

# Token dich vu inolink_backend tren moodle.inolink.vn (khoa theo IP VPS).
moodle.token=$(cat /root/inolink/moodle-backend.token)

# Khoa ky JWT, sinh moi cho may chu nay (khoa cu tung nam trong git, coi nhu da lo).
# Doi khoa -> moi nguoi phai dang nhap lai.
app.jwt.secret=$(openssl rand -base64 48 | tr -d '/+=\n')

# Chi nghe trong may; ra ngoai phai qua Nginx (HTTPS).
server.address=127.0.0.1
server.port=8080
app.upload.dir=/var/lib/inolink/uploads
EOF
    chown root:inolink $CFG
    chmod 640 $CFG
    echo "  da tao $CFG (chi root sua, chi inolink doc)"
fi

echo "== 4. Dich vu systemd =="
cat > /etc/systemd/system/inolink-backend.service <<'EOF'
[Unit]
Description=InoLink LMS backend (Spring Boot)
After=network-online.target
Wants=network-online.target

[Service]
User=inolink
Group=inolink
WorkingDirectory=/var/lib/inolink
ExecStart=/usr/bin/java -Xms256m -Xmx768m -XX:+ExitOnOutOfMemoryError \
    -jar /opt/inolink/backend.jar \
    --spring.config.additional-location=file:/etc/inolink/backend.properties
# Spring Boot thoat bang ma 143 khi bi dung binh thuong.
SuccessExitStatus=143
Restart=on-failure
RestartSec=10
# Tran 1,2 GB: may con 2 web khac + Moodle + PostgreSQL.
MemoryMax=1200M

# Gioi han quyen: chi ghi duoc /var/lib/inolink (va /tmp rieng).
NoNewPrivileges=true
PrivateTmp=true
ProtectSystem=strict
ProtectHome=true
ReadWritePaths=/var/lib/inolink

[Install]
WantedBy=multi-user.target
EOF
systemctl daemon-reload
systemctl enable inolink-backend >/dev/null 2>&1
if [ -f /opt/inolink/backend.jar ]; then
    systemctl restart inolink-backend
    echo "  da khoi dong lai (co jar)"
else
    echo "  da cai dich vu, CHUA chay: chua co jar -> chay trien-khai.ps1 tren Windows"
fi

echo "== 5. Nginx $TEN_MIEN =="
F=/etc/nginx/sites-available/$TEN_MIEN
if [ -e $F ]; then
    echo "  $F da co -> giu nguyen"
else
    cat > $F <<'EOF'
# Giao dien hoc vien + backend InoLink (Spring Boot o 127.0.0.1:8080).
server {
    listen 80;
    listen [::]:80;
    server_name lms.inolink.vn;

    # Nhap hoc vien tu Excel, anh: backend gioi han 6 MB, chua them chut.
    client_max_body_size 10M;

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_set_header X-Forwarded-Host $host;
        proxy_set_header X-Forwarded-Port $server_port;
        # Backend lam proxy video/PDF tu Moodle: day thang cho hoc vien, khong gom vao dia tam.
        proxy_buffering off;
        proxy_read_timeout 300;
    }
}
EOF
    ln -sf $F /etc/nginx/sites-enabled/$TEN_MIEN
    if ! nginx -t >/dev/null 2>&1; then
        nginx -t
        rm -f /etc/nginx/sites-enabled/$TEN_MIEN
        echo "  CAU HINH LOI -> da go, Nginx giu nguyen nhu cu"; exit 1
    fi
    systemctl reload nginx
    certbot --nginx -d $TEN_MIEN --redirect --non-interactive
fi

echo "== 6. Sao luu: them cau hinh backend =="
if [ -f ~adino/sao-luu-moodle.sh ]; then
    install -m 750 -o root -g root ~adino/sao-luu-moodle.sh /usr/local/sbin/inolink-saoluu
    echo "  da cap nhat script sao luu (co them /etc/inolink, dich vu, Nginx lms)"
fi

echo "== KIEM TRA =="
printf "  dich vu inolink-backend: %s / %s\n" "$(systemctl is-enabled inolink-backend)" "$(systemctl is-active inolink-backend || true)"
printf "  file bi mat: %s\n" "$(stat -c '%U:%G %a' $CFG)"
printf "  http -> https $TEN_MIEN: %s\n" "$(curl -s -o /dev/null -w %{http_code} http://$TEN_MIEN/)"
printf "  https $TEN_MIEN (502 la dung khi chua co jar): %s\n" "$(curl -s -o /dev/null -w %{http_code} https://$TEN_MIEN/)"
for d in aiot.inolink.vn stem3d.inolink.vn moodle.inolink.vn; do
    printf "  %-20s HTTP %s (phai giong buoc 0)\n" $d "$(curl -s -o /dev/null -w %{http_code} https://$d/)"
done
certbot certificates 2>/dev/null | grep -A2 "$TEN_MIEN" | grep -E "Expiry" || true
free -h | head -2
