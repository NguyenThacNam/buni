import DOMPurify from "dompurify";

/**
 * Lọc HTML lấy từ LMS trước khi đưa vào trang.
 *
 * Nội dung bài đọc, bài diễn đàn, đề trắc nghiệm, mô tả khóa học đều do người
 * soạn trên Moodle và buni hiển thị bằng dangerouslySetInnerHTML. Moodle đã tự
 * lọc một lớp, nhưng nếu chỉ tin vào lớp đó thì một bài có chèn mã (ví dụ từ tài
 * khoản giáo viên bị chiếm) sẽ chạy thẳng trên trình duyệt học viên — và phiên
 * đăng nhập buni đang nằm trong localStorage, mã đó đọc được.
 *
 * DOMPurify giữ nguyên chữ, ảnh, bảng, video, âm thanh; chỉ bỏ script, thuộc tính
 * sự kiện (onclick, onerror...), đường dẫn "javascript:" và các thẻ nguy hiểm.
 */

// Khung nhúng chỉ cho phép từ các nguồn video/bài giảng quen thuộc. Khung từ
// nguồn lạ bị bỏ (có thể là trang lừa đảo đội lốt bài học).
const NGUON_KHUNG_HOP_LE = [
  /^https:\/\/(www\.)?youtube(-nocookie)?\.com\//,
  /^https:\/\/player\.vimeo\.com\//,
  /^https:\/\/(www\.)?google\.com\/maps\//,
  /^https:\/\/docs\.google\.com\//,
  /^https:\/\/([a-z0-9-]+\.)?buni\.vn\//,
];

DOMPurify.addHook("uponSanitizeElement", (node, data) => {
  if (data.tagName !== "iframe") return;
  const src = node.getAttribute("src") || "";
  if (!NGUON_KHUNG_HOP_LE.some((re) => re.test(src))) node.remove();
});

// Link mở tab mới thì chặn trang đích điều khiển ngược lại tab buni.
DOMPurify.addHook("afterSanitizeAttributes", (node) => {
  if (node.tagName === "A" && node.getAttribute("target") === "_blank") {
    node.setAttribute("rel", "noopener noreferrer");
  }
});

const CAU_HINH = {
  ADD_TAGS: ["iframe"],
  ADD_ATTR: ["target", "allow", "allowfullscreen", "frameborder"],
  FORBID_TAGS: ["style", "form", "input", "button", "textarea", "select"],
};

export function lamSachHtml(html) {
  if (!html) return html;
  return DOMPurify.sanitize(html, CAU_HINH);
}
