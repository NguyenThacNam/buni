package com.bkap.UserModule.backend.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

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
 * Tạo và xóa buổi điểm danh ngay trên buni.
 *
 * Moodle mở sẵn ba hàm cho việc này: add_attendance (tạo hoạt động điểm danh
 * trong khóa), add_session (tạo buổi) và remove_session (xóa buổi). Thử ngày
 * 13/10/2026: add_attendance CHỈ nhận courseid và name, gửi kèm tham số khác là
 * Moodle trả invalidparameter.
 *
 * KHÔNG có hàm đổi tên hay xóa hoạt động điểm danh. Vì vậy màn hình quản trị chỉ
 * cho tạo hoạt động khi khóa chưa có cái nào, còn sửa tên hay xóa thì phải làm
 * tay bên Moodle — nói rõ điều này trên giao diện để người dùng khỏi bấm nhầm.
 */
@Service
public class AdminAttendanceService {

	/** Múi giờ nhập liệu. Máy chủ LMS đang đặt UTC nên không dựa vào giờ hệ thống. */
	private static final ZoneId MUI_GIO = ZoneId.of("Asia/Ho_Chi_Minh");

	/** Một hoạt động điểm danh trong khóa. */
	public record HoatDong(int cmid, int instance, String ten) {

		public int getCmid() {
			return cmid;
		}

		public int getInstance() {
			return instance;
		}

		public String getTen() {
			return ten;
		}
	}

	/** Một buổi điểm danh. */
	public record Buoi(int id, long batDau, int phut, String moTa, boolean daQua) {

		public int getId() {
			return id;
		}

		public long getBatDau() {
			return batDau;
		}

		public int getPhut() {
			return phut;
		}

		public String getMoTa() {
			return moTa;
		}

		public boolean isDaQua() {
			return daQua;
		}

		/** Chuỗi "20/10/2026 08:00" để hiển thị, đã đổi về giờ Việt Nam. */
		public String getGioHienThi() {
			return java.time.Instant.ofEpochSecond(batDau).atZone(MUI_GIO)
					.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
		}
	}

	@Autowired
	private MoodleConfig moodleConfig;

	private final RestTemplate restTemplate = new RestTemplate();
	private final ObjectMapper objectMapper = new ObjectMapper();

	/** Các hoạt động điểm danh có trong khóa. */
	public List<HoatDong> hoatDongTrongKhoa(int courseId) throws Exception {
		MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
		ts.add("courseid", String.valueOf(courseId));
		JsonNode r = goiMoodle("core_course_get_contents", ts);

		List<HoatDong> ket = new ArrayList<>();
		for (JsonNode muc : r) {
			for (JsonNode m : muc.path("modules")) {
				if ("attendance".equals(m.path("modname").asText())) {
					ket.add(new HoatDong(m.path("id").asInt(), m.path("instance").asInt(),
							m.path("name").asText("Điểm danh")));
				}
			}
		}
		return ket;
	}

	/** Tạo hoạt động điểm danh mới cho khóa, trả về id của hoạt động. */
	public int taoHoatDong(int courseId, String ten) throws Exception {
		MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
		ts.add("courseid", String.valueOf(courseId));
		ts.add("name", ten == null || ten.isBlank() ? "Điểm danh" : ten.trim());
		return goiMoodle("mod_attendance_add_attendance", ts).path("attendanceid").asInt();
	}

	/** Các buổi của một hoạt động, buổi mới nhất lên đầu. */
	public List<Buoi> danhSachBuoi(int attendanceId) throws Exception {
		MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
		ts.add("attendanceid", String.valueOf(attendanceId));
		JsonNode r = goiMoodle("mod_attendance_get_sessions", ts);

		long bayGio = System.currentTimeMillis() / 1000;
		List<Buoi> ket = new ArrayList<>();
		for (JsonNode b : r) {
			long batDau = b.path("sessdate").asLong();
			int giay = b.path("duration").asInt();
			ket.add(new Buoi(b.path("id").asInt(), batDau, giay / 60, chuThuan(b.path("description").asText("")),
					batDau + giay < bayGio));
		}
		ket.sort((a, b) -> Long.compare(b.batDau(), a.batDau()));
		return ket;
	}

	/**
	 * Tạo buổi điểm danh. Lặp lại hằng tuần nếu soTuan > 1 — tạo luôn các buổi của
	 * những tuần sau, cùng giờ cùng thứ.
	 *
	 * @return số buổi đã tạo
	 */
	public int taoBuoi(int attendanceId, LocalDateTime batDau, int soPhut, String moTa, int soTuan) throws Exception {
		int lan = Math.max(1, soTuan);
		for (int i = 0; i < lan; i++) {
			long moc = batDau.plusWeeks(i).atZone(MUI_GIO).toEpochSecond();
			MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
			ts.add("attendanceid", String.valueOf(attendanceId));
			ts.add("sessiontime", String.valueOf(moc));
			ts.add("duration", String.valueOf(Math.max(1, soPhut) * 60));
			if (moTa != null && !moTa.isBlank()) {
				ts.add("description", moTa.trim());
			}
			goiMoodle("mod_attendance_add_session", ts);
		}
		return lan;
	}

	/**
	 * Xóa một buổi.
	 *
	 * Xóa buổi là MẤT luôn dữ liệu điểm danh của buổi đó, không khôi phục được —
	 * khác với gỡ ghi danh (vẫn giữ bài làm). Giao diện phải hỏi lại trước khi gọi.
	 */
	public void xoaBuoi(int sessionId) throws Exception {
		MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
		ts.add("sessionid", String.valueOf(sessionId));
		goiMoodle("mod_attendance_remove_session", ts);
	}

	// ─────────────────────────────────────────────────────────────

	private JsonNode goiMoodle(String ham, MultiValueMap<String, String> thamSo) throws Exception {
		String url = moodleConfig.getBaseUrl() + "?wstoken=" + moodleConfig.getToken() + "&wsfunction=" + ham
				+ "&moodlewsrestformat=" + moodleConfig.getWsFormat();

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
		String phanHoi = restTemplate.postForObject(url, new HttpEntity<>(thamSo, headers), String.class);
		JsonNode r = objectMapper.readTree(phanHoi == null ? "{}" : phanHoi);

		if (r.has("exception")) {
			String ma = r.path("errorcode").asText("");
			String goc = r.path("message").asText("");
			throw new IllegalStateException(switch (ma) {
			case "accessexception" -> "Hàm " + ham + " chưa được bật cho buni trong dịch vụ TokenBuni.";
			case "nopermissions" -> "Tài khoản dịch vụ của buni chưa đủ quyền làm việc này trên LMS.";
			default -> goc.isBlank() ? "LMS từ chối yêu cầu (" + ma + ")" : goc;
			});
		}
		return r;
	}

	/** Mô tả buổi do Moodle trả về kèm thẻ HTML, bỏ thẻ cho gọn bảng. */
	private String chuThuan(String html) {
		return html == null ? "" : html.replaceAll("<[^>]*>", " ").replace("&nbsp;", " ").replaceAll("\\s+", " ").trim();
	}
}
