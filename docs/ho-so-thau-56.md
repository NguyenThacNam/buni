# Hồ sơ thầu — Hạng mục 56: "Phần mềm hệ thống hỗ trợ giảng dạy và học tập E-Learning LMS"

InoLink LMS phải đáp ứng bản mô tả kỹ thuật này khi nghiệm thu. Lần đối chiếu gần nhất: 06/10/2026.
Subagent `doi-chieu-ho-so-thau` dùng file này.

> **Còn thiếu nguyên văn bản mô tả kỹ thuật.** Bản gốc là ảnh chụp, gửi trong một phiên làm việc cũ, không được lưu lại.
> Dưới đây là bản tóm tắt sau khi đối chiếu. Cần chép nguyên văn từng yêu cầu vào mục "Nguyên văn"
> để lần sau đối chiếu được từng dòng.

## Phạm vi

- **Không tính vào hệ thống này:** phần STEM / mô phỏng. Chủ dự án làm bằng hệ thống khác.

## Đã đáp ứng (buni + Moodle, tính đến 13/10/2026)

| Nhóm yêu cầu | Đáp ứng bằng |
|---|---|
| Quản lý nội dung học: PDF, video, bài đọc, SCORM, H5P | Trang học `/hoc/:courseId`: pdf.js, trình phát video, khung nhúng SCORM/H5P |
| Thi cử, kiểm tra | Làm bài và xem kết quả trên giao diện; Moodle chấm, đếm lượt, khóa khi hết giờ |
| Thông báo | Chuông thông báo (message_popup của Moodle) |
| Diễn đàn | Bảng tin khóa học (chỉ đọc; trả lời diễn đàn trên giao diện chưa làm) |
| Phân quyền 4 cấp | Vai trò của Moodle |
| Theo dõi tiến độ, khóa bài theo điều kiện | Theo dõi hoàn thành của Moodle, hiện trên trang học và trang Tổng quan |
| Điểm danh | Học viên xem và tự điểm danh; admin tạo buổi ở `/admin/diem-danh` |
| Dashboard, báo cáo | Trang Tổng quan; `/admin/bao-cao` (tiến độ, điểm quiz, điểm danh, xuất Excel) |
| Sao lưu | Moodle có sẵn chức năng. **Nhưng VPS cũ hỏng mà không có bản sao lưu nào**: máy mới phải đặt lịch sao lưu trước khi nghiệm thu (xem `moodle-cau-hinh.md` mục 8) |

## Còn thiếu — theo thứ tự đã thống nhất

1. **Đủ loại câu hỏi trắc nghiệm.** Giao diện mới hiện được câu chọn một đáp án.
   Còn thiếu: đúng/sai, câu hỏi số, ghép nối, tự luận, kéo thả, câu hỏi nhóm. Khoảng 2–3 buổi.
   **Đây là chỗ hở lớn nhất khi nghiệm thu.**
2. **Nộp bài tập (assign) trên giao diện.** Khoảng 1 buổi.
3. **Huy hiệu / gamification** hiện trên giao diện. Khoảng nửa buổi.
4. **Lớp học trực tuyến.** Moodle có sẵn BigBlueButton và LTI, chỉ thiếu máy chủ họp. Ba hướng:
   - dán link Meet/Zoom vào khóa: rẻ nhất;
   - plugin Jitsi;
   - dựng máy chủ BigBlueButton riêng.
   **Chờ chủ dự án cho biết**: trường dạy trực tuyến nhiều hay ít?

## Nguyên văn yêu cầu

_(chưa có — dán bản mô tả kỹ thuật vào đây)_
