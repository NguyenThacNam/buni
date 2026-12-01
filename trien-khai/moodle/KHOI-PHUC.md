# Khôi phục Moodle InoLink từ bản sao lưu trên Google Drive

Dùng khi VPS hỏng hẳn, hoặc Moodle hỏng mà phải quay về một ngày cũ.
Bản sao lưu do `sao-luu-moodle.sh` tạo hằng đêm. Cấu trúc trên Drive ghi ở đầu file đó.

## Cần có trong tay

- Quyền vào tài khoản Google chứa sao lưu.
- **2 mật khẩu mã hóa rclone** (password + salt), cất ở trình quản lý mật khẩu. Thiếu là không mở được gì.
- (Nên có) **Client ID + Client secret** của project Google Cloud `inolink-backup`. Không bắt buộc cho khôi phục
  (xem bước 2), nhưng cần để VPS mới sao lưu tiếp vào đúng thư mục cũ.
- VPS mới, Ubuntu 24.04.

## Các bước

1. **Dựng lại phần mềm** theo `docs/moodle-cau-hinh.md`: PHP 8.3, PostgreSQL 17 (kho apt.postgresql.org), Nginx.
   Chưa cài Moodle, chưa tạo CSDL.

2. **Nối lại Drive** trên VPS mới: cài rclone, chạy `rclone authorize` qua đường hầm SSH như lần đầu,
   nhưng **xin quyền `drive.readonly`**, không xin `drive.file`.
   Lý do: `drive.file` chỉ thấy file do **chính mã ứng dụng (client ID)** đã tạo ra chúng. Lúc khôi phục, lỡ dùng mã khác,
   hay mã cũ đã bị xóa, thì sẽ không thấy gì. `drive.readonly` thấy mọi file, mà chỉ được đọc.
   ```bash
   ssh -L 53682:127.0.0.1:53682 adino@<IP VPS mới>      # trên Windows
   rclone authorize "drive" "eyJzY29wZSI6ImRyaXZlLnJlYWRvbmx5In0"   # trên VPS, mở link hiện ra bằng trình duyệt Windows
   ```
   Tạo lại 2 remote, **gõ đúng 2 mật khẩu mã hóa cũ**:
   ```bash
   sudo rclone config create gdrive drive scope=drive.readonly token='<token>'
   sudo rclone config create gdrive-mahoa crypt remote=gdrive:inolink-linux-backup password='<mk1>' password2='<mk2>' directory_name_encryption=false --obscure
   sudo rclone lsf gdrive-mahoa:moodle/hang-ngay/     # thấy danh sách ngày là mật khẩu đúng
   ```

3. **Tải bản muốn khôi phục về**, ví dụ bản mới nhất:
   ```bash
   N=$(sudo rclone lsf --dirs-only gdrive-mahoa:moodle/hang-ngay/ | sort | tail -1 | tr -d /)
   sudo rclone copy gdrive-mahoa:moodle/hang-ngay/$N /root/khoi-phuc/
   cat /root/khoi-phuc/phien-ban.txt   # commit Moodle và plugin của bản này
   ```

4. **Mã nguồn đúng phiên bản**: `git clone` Moodle và 2 plugin như lúc cài, rồi `git checkout` đúng commit ghi trong `phien-ban.txt`.

5. **Cấu hình**: `sudo tar -C / -xzf /root/khoi-phuc/cau-hinh.tar.gz`. Lệnh này trả về `config.php`, `/root/inolink/`
   (mật khẩu CSDL, token backend), cấu hình Nginx, PHP, cron. Lấy chứng chỉ HTTPS mới bằng certbot.

6. **CSDL**: tạo user + CSDL `moodle` với mật khẩu trong `/root/inolink/moodle-db.pass`, rồi:
   ```bash
   sudo -u postgres pg_restore -d moodle --no-owner --role=moodleuser /root/khoi-phuc/moodle-db.dump
   ```

7. **moodledata**:
   ```bash
   sudo mkdir -p /var/moodledata && sudo tar -C /var/moodledata -xzf /root/khoi-phuc/moodledata-khac.tar.gz
   sudo rclone copy gdrive-mahoa:moodle/filedir /var/moodledata/filedir
   sudo chown -R www-data:www-data /var/moodledata
   ```

8. **Hoàn tất**: `sudo -u www-data php /var/www/moodle/admin/cli/purge_caches.php`, rồi đăng nhập thử.
   IP VPS mới khác IP cũ thì chạy lại `thiet-lap-inolink.php --ip=<IP mới>`, và sửa "Valid from IP" của token cũ.

## Diễn tập

Sao lưu chưa từng khôi phục thử thì coi như chưa có. **Mỗi tháng làm thử một lần** trên một VPS tạm hoặc máy ảo:
đi hết các bước trên, đăng nhập được, mở được một khóa học có tệp. Ghi ngày diễn tập vào đây.

| Ngày diễn tập | Bản dùng | Kết quả | Ghi chú |
|---|---|---|---|
| | | | |
