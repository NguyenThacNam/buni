# InoLink LMS

Hệ thống học trực tuyến (LMS) của **InoLink**, thuộc INOVERSE. Tiền thân là "buni" (`buni.vn`), làm cho BKAP / Bachkhoa Aptech.
Trong code và tên thư mục vẫn còn nhiều chữ `buni`, `bkap`. Đổi tên dần, không đổi một lượt.

Học viên **chỉ nhìn thấy giao diện của mình**. Moodle chạy phía sau, lo dữ liệu, chấm bài, ghi danh, quyền.

## Tình hình hiện tại (01/12/2026)

- **VPS cũ hỏng hẳn, mất cả Moodle lẫn dữ liệu, không có bản sao lưu.** `buni.vn` và `lms.buni.vn` đã chết.
- Việc trước mắt: dựng **Moodle mới trên VPS Linux mới, dành riêng cho InoLink**. Làm theo [docs/moodle-cau-hinh.md](docs/moodle-cau-hinh.md).
  - VPS: Ubuntu 24.04.5, máy `inolink-vps01`, đăng nhập bằng user `adino` (không phải root).
  - `https://moodle.inolink.vn`: Moodle.
  - `https://lms.inolink.vn`: giao diện học viên + backend, thay cho `buni.vn`.
  - Hai địa chỉ cùng tên miền gốc `inolink.vn`, đây là điều kiện để khung nhúng SCORM/H5P (`KhungLms`) giữ được phiên Moodle.
  - Trên cùng VPS còn 2 web khác đang chạy thật: `aiot.inolink.vn`, `stem3d.inolink.vn` (Docker, cổng 8090/8091).
    **Không đụng vào cấu hình, container hay chứng chỉ của chúng.**
  - Đã chốt (01/12/2026): **Moodle 5.3 LTS** (bảo mật tới 10/2029), cài thẳng lên máy, không Docker:
    Nginx sẵn có + PHP 8.3-FPM + PostgreSQL 16 của Ubuntu. Sao lưu đẩy lên **Google Drive**.
- Code còn nguyên: GitHub `NguyenThacNam/buni`, nhánh làm việc `lms-api`.

## Kiến trúc

```
Trình duyệt ──► React (bkap-ai-courses) ──► Spring Boot (BKAP-Courses) ──► Moodle (REST API)
                 build xong chép vào static/ của Spring Boot, chạy chung một origin
```

- **Không có CSDL riêng.** JPA/PostgreSQL đã gỡ. Danh mục, khóa học, ghi danh, điểm, điểm danh đều đọc và ghi thẳng
  vào Moodle. Bỏ `bkap-ai-courses.sql` và `nang-cap-csdl-server.sql`: đó là di sản, không còn dùng.
- **Đăng nhập** (`MoodleAuthService`): backend gọi `<moodle>/login/token.php?service=buni_login` để kiểm mật khẩu.
  Nhận được token là mật khẩu đúng. Token Moodle của học viên được mã hóa rồi nhét trong JWT của mình
  (access 15 phút, refresh 7 ngày, không lưu ở đâu). Đổi mật khẩu bên Moodle là có hiệu lực ngay.
- **Hai loại token Moodle — đừng lẫn:**
  - *token dịch vụ* (`moodle.token`): việc quản trị — tạo/sửa tài khoản, ghi danh, danh mục, proxy file, điểm danh của admin.
  - *token học viên* (dịch vụ `buni_login`): mọi việc phải ghi dưới tên người học — làm bài kiểm tra
    (`LmsQuizService`), đánh dấu đã xem, thông báo, diễn đàn, tự điểm danh.
- **File PDF/video**: backend làm proxy `webservice/pluginfile.php` bằng token dịch vụ, nhận đường dẫn ký JWT 30 phút
  (`/api/v1/learn/file?t=...`). Học viên không bao giờ thấy token Moodle.
- **SCORM / H5P**: nhúng trình phát của Moodle vào trang (`KhungLms`), nạp bằng vé `auth_userkey`.
- **Trang quản trị** là Thymeleaf trong chính backend: `/admin/hoc-vien`, `/admin/ghi-danh`, `/admin/diem-danh`,
  `/admin/bao-cao`, `/admin/user/import` (nhập học viên từ Excel). Chuỗi bảo mật riêng, có CSRF.

## Thư mục

```
BKAP-Courses-FE/                    ← gốc repo git
├── CLAUDE.md
├── docs/
│   ├── moodle-cau-hinh.md          checklist dựng Moodle: plugin, 2 dịch vụ, danh sách hàm, quyền, sao lưu
│   └── ho-so-thau-56.md            đối chiếu hồ sơ thầu hạng mục 56
└── project/
    ├── BKAP-Courses/               backend Spring Boot 4.0.6, Java 17
    │   └── src/main/
    │       ├── java/com/bkap/      CoursesModule (học, quiz, danh mục) · UserModule (đăng nhập, admin) · config
    │       └── resources/          application.properties · secrets.properties (KHÔNG lên git) · templates/admin
    └── bkap-ai-courses/            frontend React 19 (CRA), Tailwind 3, react-router 7
```

## Lệnh

| Việc | Lệnh (chạy trong thư mục tương ứng) |
|---|---|
| Chạy frontend dev, cổng 3001 | `bkap-ai-courses`: `npm start` |
| Build frontend vào backend | `bkap-ai-courses`: `npm run build:be` (xóa sạch rồi chép lại `BKAP-Courses/src/main/resources/static/`) |
| Kiểm tra backend biên dịch được | `BKAP-Courses`: `./mvnw -o clean compile`. Phải thấy dòng "Compiling N source files", xem mục Bẫy |
| Chạy backend, cổng 8080 | `BKAP-Courses`: `./mvnw -o -q spring-boot:run` (chạy riêng, không nối thêm lệnh dự phòng phía sau) |

| **Triển khai lên VPS** | Windows: `powershell -ExecutionPolicy Bypass -File trien-khaiackend	rien-khai.ps1` (code phải commit trước) |
| Cài môi trường VPS (một lần) | VPS: `sudo bash cai-dat-vps.sh` (file ở `trien-khai/backend/`, chép lên bằng `scp`) |

Trên VPS: backend là dịch vụ `inolink-backend` (`sudo systemctl status/restart inolink-backend`,
nhật ký `sudo journalctl -u inolink-backend -f`), jar ở `/opt/inolink/backend.jar` (bản trước: `backend.jar.cu`),
bí mật ở `/etc/inolink/backend.properties`. `secrets.properties` không bị đóng vào jar (`maven-jar-plugin` excludes).

Tắt backend thì phải tắt hẳn tiến trình đang giữ cổng 8080. Chỉ dừng Maven thì JVM con vẫn sống,
lần chạy sau bám nhầm vào bản cũ.

## Cấu hình và bí mật

- `secrets.properties` (bị `.gitignore`): `moodle.token`, `app.jwt.secret`, `moodle.jwt.secret` (chưa dùng).
  Mẫu ở `secrets.properties.example`. Thiếu file thì app dừng ngay lúc khởi động — cố ý.
- `application.properties`: `moodle.site-url`, `moodle.base-url`, `app.cors.allowed-origins`, thời hạn JWT.
  Tùy chọn `moodle.login-service` (mặc định `buni_login`).
- `bkap-ai-courses/.env*`: `REACT_APP_API_BASE_URL`, `REACT_APP_LMS_URL`.
- **Không bao giờ** ghi bí mật vào `application.properties`, vào comment, vào log, hay vào URL in ra log
  (URL REST của Moodle chứa `wstoken`).

## Quy tắc đã chốt với chủ dự án

1. **Không có lối sang Moodle** trong giao diện học viên: không link, không nút "Mở trên LMS".
   Nội dung giao diện chưa dựng lại được thì nhúng trình phát Moodle vào trang, hoặc báo học viên liên hệ giáo viên.
2. **Không tùy biến giao diện Moodle** (theme, logo). Học viên không nhìn thấy Moodle.
3. **Trung tâm cấp phát:** không có tự đăng ký tài khoản, không tự ghi danh. Admin tạo tài khoản và gán khóa.
   Chưa ghi danh thì không xem được tài liệu (`/api/v1/learn/**` phải kiểm tra). Admin ghi danh hay gỡ ghi danh
   là đẩy sang Moodle ngay.
4. **Code bỏ đi thì comment lại**, kèm ghi chú vì sao tắt và cái gì thay thế. Không xóa.
5. **Không tự commit, push, hay đóng gói jar.** Chủ dự án tự làm. Chỉ biên dịch và chạy thử.
6. **Đổi hướng lớn hay tính năng mới** thì trình bày kế hoạch và các câu cần chốt trước, chờ duyệt rồi mới code.
   Sửa lỗi nhỏ, việc đã chốt thì làm luôn.
7. **Không thử nghiệm trên hệ thống thật** khi chưa hỏi: tạo tài khoản, ghi danh vào khóa có học viên thật, v.v.
8. Code mới theo thói quen sẵn có: tên biến, tên hàm và comment **bằng tiếng Việt** như phần còn lại
   (`dangTai`, `goiMoodle`, `layNoiDung`…). Comment giải thích *vì sao*, không lặp lại code.

## Giao diện InoLink (sắp làm)

- Logo: chữ **INOLINK** in hoa, font đứng hẹp, màu navy **`#102653`**.
- Hướng đã chọn: **kiểu Coursera**. Nền trắng, thoáng, nhiều khoảng trống, xanh làm điểm nhấn.
  - Màu chính: navy `#102653` lấy từ logo. Nút, link: một màu xanh sáng hơn, **chưa chốt mã**.
  - Thay màu đỏ BKAP (`primary: #C8102E` trong `tailwind.config.js`) và các chữ "BACHKHOA EDUCATION", "BKAP AI".
  - Font tiêu đề nên là loại đứng hẹp, có đủ dấu tiếng Việt, cho hợp logo. Chưa chốt.
- Dùng skill `impeccable`: `document` để ghi lại hệ thiết kế hiện có → định hướng mới → `polish` từng trang.
  Xong thì soát lại bằng `web-design-guidelines`.

## Lộ trình

1. Dựng Moodle mới cho InoLink + nối backend. Xem [docs/moodle-cau-hinh.md](docs/moodle-cau-hinh.md).
2. Đổi giao diện sang InoLink.
3. Làm nốt 4 mục hồ sơ thầu còn thiếu. Xem [docs/ho-so-thau-56.md](docs/ho-so-thau-56.md).
4. **SSO cho đối tác.** Chưa rõ chiều nào: người của đối tác đăng nhập vào InoLink, hay học viên InoLink sang hệ thống đối tác?
   Chưa rõ giao thức: OIDC, SAML, hay JWT ký chung. Hỏi rõ trước khi thiết kế.

## Rủi ro bảo mật còn treo

- Token dịch vụ xin được vé `auth_userkey` cho **mọi** tài khoản, kể cả admin. Chốt chặn là "Valid from IP" của token
  (khóa vào IP VPS), **không phải** "IP restriction" của `auth_userkey` (cái đó đòi IP học viên). Xem `moodle-cau-hinh.md` mục 6.
- Refresh token 7 ngày, không thu hồi được (không lưu ở đâu). Cân nhắc rút ngắn.
- Nội dung HTML từ Moodle phải lọc qua `src/utils/lamSachHtml.js` (DOMPurify) trước khi `dangerouslySetInnerHTML`.

## Skill và subagent (trong `E:\BkCr\.claude\`)

- Skill: `security-audit` (Cloudflare), `impeccable` (giao diện), `web-design-guidelines` (Vercel).
  Nguồn và biện pháp an toàn ghi ở `.claude/skills/NGUON-GOC.md`. Với Impeccable: **không bật hook, không dùng chế độ
  `live`/`generate`**, thống kê đã tắt.
- Subagent: `kiem-tra-bao-mat`, `kiem-tra-moodle`, `doi-chieu-ho-so-thau`, cùng 4 subagent đi kèm Impeccable.

## Bẫy đã gặp

- **Biên dịch báo thành công giả:** extension Java của VS Code tự biên dịch vào `target/classes` khi lưu file, kể cả lúc
  code lỗi. `mvnw compile` sau đó thấy không có gì để biên dịch, báo BUILD SUCCESS. Luôn dùng `clean compile`.
- **Thử form tiếng Việt bằng curl trong Git Bash ra 400 giả:** curl chuyển chữ qua bảng mã cp1252, Tomcat từ chối.
  Mã hóa trước bằng `encodeURIComponent` của node, rồi gửi bằng `--data`.
- **Moodle trả lỗi kèm HTTP 200**, thân là JSON. Phải đọc thân, đừng tin mã trạng thái.
- **Đường dẫn tương đối trong HTML từ Moodle**: lúc chạy dev, frontend ở 3001 còn backend ở 8080, nên phải ghép origin
  (`ganGocVaoHtml`). Khi build thật thì cùng origin, không cần.
- **Script `.sh` soạn trên Windows bị đổi xuống dòng thành CRLF** (công cụ soạn thảo, cả `sed -i` của Git Bash).
  Chép lên Linux bằng `scp` là hỏng (`$'': command not found`). `.gitattributes` chỉ sửa khi vào git, không sửa file trên ổ.
  Trước khi `scp`: kiểm `grep -c $'' file` = 0; đổi bằng Python (`replace(b'
', b'
')`), đừng dùng `sed -i`.
- Spring Security mặc định chặn nhúng iframe (`X-Frame-Options: DENY`); đã thay bằng CSP `frame-ancestors`.
