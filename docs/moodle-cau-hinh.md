# Cấu hình Moodle cho InoLink LMS

Danh sách những gì Moodle phải có để backend (Spring Boot) và giao diện học viên chạy được.
Danh sách hàm lấy từ chính code (quét ngày 01/12/2026); thêm hàm mới vào code thì cập nhật ở đây.
Subagent `kiem-tra-moodle` dò được Moodle thật đã đủ chưa.

> **Đã dựng 01/12/2026 trên `moodle.inolink.vn`.** Mục 3–6 do script `trien-khai/moodle/thiet-lap-inolink.php` làm tự động
> (chạy: `sudo -u www-data php thiet-lap-inolink.php --ip=<IP backend>`, chạy lại nhiều lần an toàn). Kết quả:
> dịch vụ `inolink_backend` (23 hàm, tải tệp, chỉ `inolink_ws`), dịch vụ `buni_login` (25 hàm), tài khoản `inolink_ws`
> (auth webservice), vai trò `inolinkws` (35 quyền), token khóa IP `103.200.23.34` nằm ở `/root/inolink/moodle-backend.token`.
> Đã thử từ VPS: token gọi được, `auth_userkey` cấp được vé. **Chưa thử:** `buni_login` (cần tài khoản học viên thử).
> Trên máy mới không còn `TokenBuni` nữa, dịch vụ backend giờ tên là `inolink_backend`.

> Bài học từ VPS cũ (hỏng hẳn, không có bản sao lưu): **làm mục 8 (sao lưu) ngay ngày đầu**, đừng để sau.

## 1. Máy chủ

Đã chốt: **Moodle 5.3 LTS**, cài thẳng lên VPS Ubuntu 24.04: Nginx + PHP 8.3-FPM + PostgreSQL 16 (gói của Ubuntu).
Từ Moodle 5.1, thư mục web gốc là `moodle/public/`; Nginx phải trỏ vào đó, không trỏ vào `moodle/`.
`auth_userkey` mới khai hỗ trợ tới Moodle 5.0, nên **thử nó ngay sau khi cài**. Không chạy được thì cài lại bằng 4.5 LTS.

- [ ] Moodle bản 4.x, PHP và CSDL đúng yêu cầu của bản đó. Chạy **HTTPS**.
      Khung nhúng SCORM/H5P cần cookie `SameSite=None; Secure`, mà cookie đó chỉ có khi chạy HTTPS.
- [ ] Múi giờ `Asia/Ho_Chi_Minh`, đồng bộ giờ qua NTP. Máy cũ từng lệch giờ làm sai hạn làm bài: chrony không tới
      được nguồn NTS mặc định, phải thêm máy chủ NTP thường vào `/etc/chrony/sources.d/`.
- [ ] Cron của Moodle chạy mỗi phút.
- [ ] SMTP để gửi thư. Thiếu SMTP thì lệnh ghi danh báo "Message was not sent" dù đã ghi danh xong;
      code đang tạm coi lỗi đó là thành công.

## 2. Plugin cần cài

- [x] Đã cài 01/12/2026 trên Moodle 5.3.1: `auth_userkey` 2025120301 (commit `64f614b`, plugin mới khai tới 5.0 nhưng cài
      và nâng cấp CSDL không lỗi), `mod_attendance` 2026111201 (commit `52e824f`). Thư mục: `public/auth/userkey`, `public/mod/attendance`.
- [ ] `auth_userkey`: đăng nhập một lần. Backend xin vé để nạp khung nhúng SCORM/H5P dưới đúng tên học viên.
      Bật ở *Quản trị → Plugin → Xác thực*.
- [ ] `mod_attendance`: điểm danh. Plugin bên thứ ba, không có sẵn.
- SCORM, H5P, Quiz, Forum, Page, Resource, URL có sẵn trong Moodle.

## 3. Cài đặt chung của site

- [ ] Bật dịch vụ web và giao thức REST.
- [ ] Bật theo dõi hoàn thành (`enablecompletion`) cho site, rồi bật trong từng khóa.
- [ ] Cho phép nhúng khung (`allowframembedding`). Thiếu nó thì khung SCORM/H5P trên trang học bị chặn.

## 4. Dịch vụ thứ nhất — token của backend

Token này nằm ở `moodle.token` trong `secrets.properties`. Trên máy cũ dịch vụ tên `TokenBuni` (id=5).
Lưu ý: hôm trước nhầm sang dịch vụ "BKAP COURSES", mất công.

- [ ] Tạo dịch vụ ngoài. **Hiện thêm… → tích "Có thể tải tệp"**: backend làm proxy cho PDF/video qua `webservice/pluginfile.php`.
- [ ] Tạo một người dùng riêng cho dịch vụ, gán vai trò riêng (trên máy cũ tên "BKAP Web Service"), rồi cấp token cho người dùng đó.
- [ ] Thêm đủ các hàm:

```
auth_userkey_request_login_url
core_completion_get_activities_completion_status
core_course_get_categories
core_course_get_contents
core_course_get_courses
core_course_get_courses_by_field
core_enrol_get_enrolled_users
core_enrol_get_users_courses
core_user_create_users
core_user_get_users
core_user_get_users_by_field
core_user_update_users
core_webservice_get_site_info
enrol_manual_enrol_users
enrol_manual_unenrol_users
mod_attendance_add_attendance
mod_attendance_add_session
mod_attendance_get_sessions
mod_attendance_remove_session
mod_attendance_update_user_status
mod_page_get_pages_by_courses
mod_quiz_get_quizzes_by_courses
mod_quiz_get_user_best_grade
```

Tùy chọn: `gradereport_user_get_grade_items`, để hiện điểm SCORM/H5P và mục "Điểm của tôi".
Hàm này cần thêm quyền `moodle/grade:viewall` và `gradereport/user:view`.

- [ ] **Quyền cho vai trò của tài khoản dịch vụ.** Trang danh sách hàm có cột *Required capabilities*, ghi rõ hàm nào cần quyền gì.
      Những quyền từng phải thêm tay: `enrol/manual:enrol`, `enrol/manual:unenrol`, `moodle/user:create`,
      `moodle/user:update`, `moodle/user:viewdetails`, `auth/userkey:generatekey`, cùng các quyền quản lý điểm danh.
      Ở ô **"Cho phép bổ nhiệm vai trò"** phải chọn *Học viên* (ghi danh chính là bổ nhiệm vai trò học viên).

## 5. Dịch vụ thứ hai — `buni_login` (token của từng học viên)

Học viên gõ mật khẩu trên giao diện; backend gọi `/login/token.php?service=buni_login` để kiểm mật khẩu và nhận
**token của chính học viên đó**. Đổi tên dịch vụ thì sửa `moodle.login-service` (mặc định `buni_login`).
Làm bài kiểm tra, xem diễn đàn, thông báo… đều gọi bằng token này, nên lượt làm bài ghi đúng tên người học.

- [ ] Tên tắt (shortname) đúng `buni_login`. Đã kích hoạt. **Không** tích "Chỉ những người dùng được ủy quyền".
- [ ] Vai trò *Người dùng đã xác thực* có `moodle/webservice:createtoken` và `webservice/rest:use`.
- [ ] Thêm đủ các hàm:

```
core_webservice_get_site_info
core_calendar_get_action_events_by_timesort
core_completion_update_activity_completion_status_manually
core_course_get_contents
core_message_mark_notification_read
message_popup_get_popup_notifications
mod_attendance_update_user_status
mod_forum_get_discussion_posts
mod_forum_get_forum_discussions
mod_forum_get_forums_by_courses
mod_page_view_page
mod_resource_view_resource
mod_url_view_url
mod_quiz_view_quiz
mod_quiz_get_quizzes_by_courses
mod_quiz_get_quiz_access_information
mod_quiz_get_user_quiz_attempts
mod_quiz_get_user_best_grade
mod_quiz_start_attempt
mod_quiz_get_attempt_data
mod_quiz_get_attempt_access_information
mod_quiz_view_attempt
mod_quiz_save_attempt
mod_quiz_process_attempt
mod_quiz_get_attempt_review
```

Danh sách này tách tự động theo token mà code dùng cho từng lời gọi. Comment trong `MoodleAuthService.java` ghi
"buni_login chỉ có core_webservice_get_site_info"; comment đó đã cũ, không khớp code. Moodle mới chạy rồi thì cho
`kiem-tra-moodle` dò lại.

## 6. auth_userkey và giới hạn IP

Hai cơ chế "giới hạn IP" khác nhau hẳn, đừng lẫn (đã đọc mã nguồn plugin commit `64f614b`):

- [ ] **"Valid from IP" của token dịch vụ** (lúc tạo token): điền **IP của VPS chạy backend** (`103.200.23.34`).
      Chỉ máy đó mới dùng được token, kể cả để xin vé đăng nhập. Đây là chốt chặn rủi ro "lộ token = vào LMS toàn quyền",
      vì token dịch vụ xin được vé cho **mọi** tài khoản, kể cả admin.
      Backend gọi `https://moodle.inolink.vn` từ chính VPS, nên Moodle thấy IP nguồn là IP công khai của VPS.
- [ ] Cài đặt của `auth_userkey`: trường đối chiếu `username`; **"IP restriction" để TẮT**.
      Bật nó lên thì mỗi lần xin vé phải gửi kèm tham số `ip` là IP của **học viên**, vé chỉ mở được từ đúng máy đó.
      Backend hiện **chưa gửi** IP học viên (`MoodleService.getMoodleAutoLoginUrl`), nên bật lên là mọi khung SCORM/H5P hỏng.
      Muốn thêm lớp này thì phải sửa backend trước: lấy IP thật của học viên từ `X-Forwarded-For` (do Nginx đặt) rồi gửi kèm.
- Máy dev (laptop chạy backend ở localhost) **không dùng được token đã khóa IP**. Cần token riêng cho dev, xem mục 7.

## 7. Nối backend với Moodle mới

- [ ] `secrets.properties`: `moodle.token` mới.
- [ ] `application.properties`: `moodle.site-url`, `moodle.base-url` (`<site>/webservice/rest/server.php`), `app.cors.allowed-origins`.
- [ ] `bkap-ai-courses/.env`: `REACT_APP_LMS_URL`.
- Backend không có CSDL riêng: danh mục, khóa học, ghi danh, điểm đều đọc thẳng từ Moodle.
  Moodle mới có gì thì giao diện hiện nấy, không phải đồng bộ hay nối mã khóa bằng tay.

## 8. Sao lưu

- [ ] Hằng ngày: dump CSDL Moodle + thư mục `moodledata` + `config.php`.
- [x] Đã làm 01/12/2026: `trien-khai/moodle/sao-luu-moodle.sh` (cài ở `/usr/local/sbin/inolink-saoluu`, cron 02:00).
      Drive: thư mục `inolink-linux-backup/moodle/`, mã hóa rclone crypt (tên thư mục đọc được). Khôi phục: `trien-khai/moodle/KHOI-PHUC.md`.
      rclone dùng OAuth client **riêng** (Google Cloud project `project-5b8cbf03-2c72-4aea-935` "My First Project",
      tổ chức `lenged11s-org`, client "rclone VPS", loại Desktop). Đừng xóa project đó, đừng tắt Drive API trong đó.
      Mã dùng chung của rclone bị Google giới hạn ghi (`RATE_LIMIT_EXCEEDED`), nên đã bỏ.
      Đổi client thì `drive.file` không thấy thư mục cũ nữa: dọn thư mục cũ TRƯỚC khi đổi.
      Lượt đầu (01/12/2026 14:56): 2 phút 31 giây, CSDL 3,5 MB.
- [ ] Chép bản sao lưu **ra khỏi VPS**: đã chốt Google Drive, đẩy bằng `rclone`. **Mã hóa trước khi đẩy**,
      vì CSDL chứa thông tin học viên và hash mật khẩu. Giữ 7 bản hằng ngày + 4 bản hằng tuần.
      Để ý dung lượng Drive: `moodledata` lớn dần theo video tải lên.
- [ ] Mỗi tháng thử khôi phục một lần. Sao lưu chưa từng thử khôi phục thì coi như chưa có.

## Đọc lỗi khi dò hàm

Gọi hàm **không kèm tham số**:
- `invalidparameter`: hàm đã có trong dịch vụ.
- `accessexception`: hàm chưa có trong dịch vụ, hoặc dịch vụ chưa tích "Có thể tải tệp" (khi tải file).
- `nopermissions`: hàm có rồi nhưng vai trò thiếu quyền. Moodle ghi tên quyền thiếu trong câu báo lỗi.

Đừng dùng `core_enrol_get_users_courses` để kiểm xem đã ghi danh chưa: thiếu quyền xem thành viên thì nó trả rỗng cho
mọi người. Muốn chắc thì xin vé `auth_userkey` cho tài khoản thử, mở `/mod/quiz/view.php?id=<cmid>`:
vào được là đang ghi danh, bị đẩy sang `/enrol/index.php` là chưa.
