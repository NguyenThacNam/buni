package com.bkap.UserModule.backend.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import com.bkap.config.MoodleConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Việc quản trị hằng ngày của trung tâm, làm ngay trên buni thay vì mở Moodle.
 *
 * KHÔNG lưu bản sao nào dưới buni: mỗi lần mở trang là hỏi thẳng Moodle, mỗi lần
 * sửa là ghi thẳng sang Moodle. Trang admin cũ từng bỏ phần quản lý người dùng
 * với lý do "hai nơi cùng giữ một sự thật thì kiểu gì cũng lệch" — lý do đó nhắm
 * vào bản sao trong CSDL của buni, không phải vào việc gọi API. Ở đây Moodle vẫn
 * là nơi duy nhất giữ dữ liệu.
 *
 * Tất cả gọi bằng token dịch vụ, nên các màn hình dùng service này phải nằm sau
 * khu /admin (đã yêu cầu quyền ADMIN trong WebConfiguration).
 */
@Service
public class AdminUserService {

	/**
	 * Một người dùng trên LMS, gom đúng các trường màn hình quản trị cần.
	 *
	 * Có thêm getter kiểu cũ vì Thymeleaf đọc thuộc tính theo quy ước getX(); record
	 * chỉ sinh ra x(), nên thiếu getter là trang trắng với lỗi khó đoán.
	 */
	public record NguoiDung(int id, String username, String ho, String ten, String hoTen, String email, String dienThoai,
			boolean biKhoa, long truyCapCuoi) {

		public int getId() {
			return id;
		}

		public String getUsername() {
			return username;
		}

		public String getHo() {
			return ho;
		}

		public String getTen() {
			return ten;
		}

		public String getHoTen() {
			return hoTen;
		}

		public String getEmail() {
			return email;
		}

		public String getDienThoai() {
			return dienThoai;
		}

		public boolean isBiKhoa() {
			return biKhoa;
		}

		public long getTruyCapCuoi() {
			return truyCapCuoi;
		}
	}

	/** Một khóa học trên LMS. */
	public record KhoaHoc(int id, String ten, String tenNgan) {

		public int getId() {
			return id;
		}

		public String getTen() {
			return ten;
		}

		public String getTenNgan() {
			return tenNgan;
		}
	}

	@Autowired
	private MoodleConfig moodleConfig;

	private final RestTemplate restTemplate = new RestTemplate();
	private final ObjectMapper objectMapper = new ObjectMapper();

	// ─────────────────────────────────────────────────────────────
	// NGƯỜI DÙNG
	// ─────────────────────────────────────────────────────────────

	/**
	 * Danh sách người dùng chưa bị xóa, lọc theo từ khóa.
	 *
	 * Lọc tại buni chứ không nhờ Moodle: Moodle chỉ so khớp từng trường một, muốn
	 * tìm "tìm ở tên HOẶC email HOẶC tên đăng nhập" phải gọi ba lần rồi tự gộp.
	 * Toàn trường vài trăm tài khoản nên tải hết về rồi lọc vẫn nhanh hơn.
	 */
	public List<NguoiDung> danhSachNguoiDung(String tuKhoa) throws Exception {
		MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
		ts.add("criteria[0][key]", "deleted");
		ts.add("criteria[0][value]", "0");
		JsonNode r = goiMoodle("core_user_get_users", ts);

		String tim = tuKhoa == null ? "" : khongDau(tuKhoa.trim());
		List<NguoiDung> ket = new ArrayList<>();
		for (JsonNode u : r.path("users")) {
			NguoiDung nd = docNguoiDung(u);
			// Hai tài khoản kỹ thuật của Moodle, không phải người học.
			if ("guest".equals(nd.username()) || "buniroot".equals(nd.username())) {
				continue;
			}
			if (tim.isEmpty() || khongDau(nd.hoTen() + " " + nd.username() + " " + nd.email()).contains(tim)) {
				ket.add(nd);
			}
		}
		return ket;
	}

	/** Một người dùng theo id, null nếu không có. */
	public NguoiDung chiTiet(int userId) throws Exception {
		MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
		ts.add("field", "id");
		ts.add("values[0]", String.valueOf(userId));
		JsonNode r = goiMoodle("core_user_get_users_by_field", ts);
		return r.isArray() && r.size() > 0 ? docNguoiDung(r.get(0)) : null;
	}

	/** Sửa thông tin cơ bản. Để trống trường nào thì trường đó giữ nguyên. */
	public void capNhat(int userId, String ho, String ten, String email, String dienThoai) throws Exception {
		MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
		ts.add("users[0][id]", String.valueOf(userId));
		themNeuCo(ts, "users[0][lastname]", ho);
		themNeuCo(ts, "users[0][firstname]", ten);
		themNeuCo(ts, "users[0][email]", email == null ? null : email.trim().toLowerCase(Locale.ROOT));
		// Điện thoại cho phép xóa trắng, nên gửi cả khi rỗng.
		ts.add("users[0][phone1]", dienThoai == null ? "" : dienThoai.trim());
		goiMoodle("core_user_update_users", ts);
	}

	/**
	 * Đặt lại mật khẩu. Moodle tự kiểm tra chính sách mật khẩu và trả lỗi nếu yếu;
	 * buni cũng kiểm trước ở NhapTaiKhoanService để báo sớm cho người nhập.
	 */
	public void datLaiMatKhau(int userId, String matKhauMoi) throws Exception {
		MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
		ts.add("users[0][id]", String.valueOf(userId));
		ts.add("users[0][password]", matKhauMoi);
		goiMoodle("core_user_update_users", ts);
	}

	/**
	 * Khóa hoặc mở tài khoản.
	 *
	 * Khóa chứ KHÔNG xóa: Moodle giữ nguyên bài làm, điểm và lịch sử học; mở lại
	 * là học tiếp được. Xóa tài khoản thì mất hết, nên buni không mở cửa cho việc
	 * đó.
	 */
	public void doiTrangThaiKhoa(int userId, boolean khoa) throws Exception {
		MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
		ts.add("users[0][id]", String.valueOf(userId));
		ts.add("users[0][suspended]", khoa ? "1" : "0");
		goiMoodle("core_user_update_users", ts);
	}

	// ─────────────────────────────────────────────────────────────
	// KHÓA HỌC VÀ GHI DANH
	// ─────────────────────────────────────────────────────────────

	/** Các khóa học trên LMS, bỏ khóa "trang chủ" (id 1) vốn không phải khóa thật. */
	public List<KhoaHoc> danhSachKhoa() throws Exception {
		JsonNode r = goiMoodle("core_course_get_courses", new LinkedMultiValueMap<>());
		List<KhoaHoc> ket = new ArrayList<>();
		for (JsonNode c : r) {
			int id = c.path("id").asInt();
			if (id == 1) {
				continue;
			}
			ket.add(new KhoaHoc(id, giaiMa(c.path("fullname").asText("")), c.path("shortname").asText("")));
		}
		return ket;
	}

	/** Học viên đang có trong khóa (chỉ vai trò student, bỏ giáo viên và trợ giảng). */
	public List<NguoiDung> hocVienTrongKhoa(int courseId) throws Exception {
		MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
		ts.add("courseid", String.valueOf(courseId));
		JsonNode r = goiMoodle("core_enrol_get_enrolled_users", ts);

		List<NguoiDung> ket = new ArrayList<>();
		for (JsonNode u : r) {
			boolean laHocVien = false;
			for (JsonNode vt : u.path("roles")) {
				if ("student".equals(vt.path("shortname").asText())) {
					laHocVien = true;
					break;
				}
			}
			if (laHocVien) {
				ket.add(docNguoiDung(u));
			}
		}
		return ket;
	}

	// ─────────────────────────────────────────────────────────────
	// DÙNG CHUNG
	// ─────────────────────────────────────────────────────────────

	private NguoiDung docNguoiDung(JsonNode u) {
		String ho = giaiMa(u.path("lastname").asText(""));
		String ten = giaiMa(u.path("firstname").asText(""));
		String hoTen = giaiMa(u.path("fullname").asText("")).trim();
		if (hoTen.isEmpty()) {
			hoTen = (ho + " " + ten).trim();
		}
		return new NguoiDung(u.path("id").asInt(), u.path("username").asText(""), ho, ten, hoTen,
				u.path("email").asText(""), u.path("phone1").asText(""), u.path("suspended").asBoolean(false),
				u.path("lastaccess").asLong(0));
	}

	/** Gọi một hàm web service của Moodle bằng token dịch vụ. */
	private JsonNode goiMoodle(String ham, MultiValueMap<String, String> thamSo) throws Exception {
		String url = moodleConfig.getBaseUrl() + "?wstoken=" + moodleConfig.getToken() + "&wsfunction=" + ham
				+ "&moodlewsrestformat=" + moodleConfig.getWsFormat();

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
		HttpEntity<MultiValueMap<String, String>> yc = new HttpEntity<>(thamSo, headers);

		String phanHoi = restTemplate.postForObject(url, yc, String.class);
		JsonNode r = objectMapper.readTree(phanHoi == null ? "{}" : phanHoi);

		// Moodle trả lỗi bằng HTTP 200 kèm trường exception, nên phải tự kiểm.
		if (r.has("exception")) {
			String ma = r.path("errorcode").asText("");
			throw new IllegalStateException(moTaLoi(ma, r.path("message").asText("")));
		}
		return r;
	}

	/** Đổi mã lỗi của Moodle thành câu tiếng Việt cho người quản trị đọc. */
	private String moTaLoi(String ma, String goc) {
		return switch (ma) {
		case "accessexception" -> "Hàm này chưa được bật cho buni trong dịch vụ TokenBuni.";
		case "nopermissions" -> "Tài khoản dịch vụ của buni chưa đủ quyền làm việc này.";
		case "invalidparameter" -> "Dữ liệu gửi sang LMS không hợp lệ: " + goc;
		case "usernotexist" -> "Không tìm thấy tài khoản này trên LMS.";
		default -> goc.isBlank() ? "LMS từ chối yêu cầu (" + ma + ")" : goc;
		};
	}

	private void themNeuCo(MultiValueMap<String, String> ts, String ten, String giaTri) {
		if (giaTri != null && !giaTri.isBlank()) {
			ts.add(ten, giaTri.trim());
		}
	}

	/** Bỏ dấu và hạ chữ thường, để gõ "nguyen" cũng tìm ra "Nguyễn". */
	private String khongDau(String s) {
		return java.text.Normalizer.normalize(s == null ? "" : s, java.text.Normalizer.Form.NFD)
				.replaceAll("\\p{M}", "").replace("Đ", "D").replace("đ", "d").toLowerCase(Locale.ROOT);
	}

	/** Moodle trả tên kèm thực thể HTML ("AI &amp; GenAI"), đổi lại cho dễ đọc. */
	private String giaiMa(String s) {
		return s == null ? "" : s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'")
				.replace("&lt;", "<").replace("&gt;", ">");
	}
}
