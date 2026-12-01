package com.bkap.UserModule.backend.service;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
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
 * Ba bảng theo dõi cả lớp: tiến độ học, điểm bài kiểm tra, điểm danh.
 *
 * Dữ liệu lấy thẳng từ LMS mỗi lần mở trang. Moodle không có hàm nào trả bảng
 * cho cả lớp trong một lần gọi (gradereport_user_get_grade_items đòi quyền
 * moodle/grade:viewall mà vai trò dịch vụ chưa có), nên bảng tiến độ và bảng
 * điểm phải gọi lần lượt từng học viên. Lớp vài chục người thì chấp nhận được,
 * lớp vài trăm sẽ chậm — khi đó nên xin thêm quyền trên để gọi một lần.
 */
@Service
public class AdminReportService {

	/** Một cột trong bảng: bài học, bài kiểm tra hoặc buổi điểm danh. */
	public record Cot(String ten, String phu) {

		public String getTen() {
			return ten;
		}

		public String getPhu() {
			return phu;
		}
	}

	/** Một dòng: học viên kèm giá trị từng cột. */
	public record Dong(int userId, String hoTen, String username, List<String> o, String tongKet) {

		public int getUserId() {
			return userId;
		}

		public String getHoTen() {
			return hoTen;
		}

		public String getUsername() {
			return username;
		}

		public List<String> getO() {
			return o;
		}

		public String getTongKet() {
			return tongKet;
		}
	}

	/** Cả bảng, đủ để vừa vẽ ra HTML vừa xuất Excel. */
	public record Bang(String tieuDe, String tenCotTongKet, List<Cot> cot, List<Dong> dong) {

		public String getTieuDe() {
			return tieuDe;
		}

		public String getTenCotTongKet() {
			return tenCotTongKet;
		}

		public List<Cot> getCot() {
			return cot;
		}

		public List<Dong> getDong() {
			return dong;
		}
	}

	@Autowired
	private MoodleConfig moodleConfig;

	@Autowired
	private AdminUserService adminUserService;

	private final RestTemplate restTemplate = new RestTemplate();
	private final ObjectMapper objectMapper = new ObjectMapper();

	// ─────────────────────────────────────────────────────────────
	// 1. TIẾN ĐỘ HỌC
	// ─────────────────────────────────────────────────────────────

	public Bang tienDo(int courseId) throws Exception {
		List<AdminUserService.NguoiDung> hocVien = adminUserService.hocVienTrongKhoa(courseId);

		List<Cot> cot = new ArrayList<>();
		List<Dong> dong = new ArrayList<>();
		Map<Integer, String> tenBai = tenCacBai(courseId);

		for (AdminUserService.NguoiDung hv : hocVien) {
			MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
			ts.add("courseid", String.valueOf(courseId));
			ts.add("userid", String.valueOf(hv.id()));
			JsonNode r = goiMoodle("core_completion_get_activities_completion_status", ts);

			List<String> o = new ArrayList<>();
			int xong = 0;
			int tong = 0;
			for (JsonNode st : r.path("statuses")) {
				if (!st.path("hascompletion").asBoolean(false)) {
					continue;
				}
				// Cột chỉ dựng một lần, theo học viên đầu tiên — mọi học viên trong cùng
				// khóa đều nhận cùng danh sách bài theo đúng thứ tự.
				if (dong.isEmpty()) {
					int cmid = st.path("cmid").asInt();
					cot.add(new Cot(tenBai.getOrDefault(cmid, "Bài " + cmid), st.path("modname").asText("")));
				}
				// Trạng thái 1 (hoàn thành) và 2 (hoàn thành, đạt) đều tính là xong;
				// trạng thái 3 là "hoàn thành nhưng chưa đạt" nên không tính.
				int tt = st.path("state").asInt(0);
				boolean daXong = tt == 1 || tt == 2;
				o.add(daXong ? "✓" : "");
				tong++;
				if (daXong) {
					xong++;
				}
			}
			dong.add(new Dong(hv.id(), hv.hoTen(), hv.username(), o,
					tong == 0 ? "—" : Math.round(xong * 100.0 / tong) + "%"));
		}
		return new Bang("Tiến độ học", "Hoàn thành", cot, dong);
	}

	// ─────────────────────────────────────────────────────────────
	// 2. ĐIỂM BÀI KIỂM TRA
	// ─────────────────────────────────────────────────────────────

	public Bang diem(int courseId) throws Exception {
		List<AdminUserService.NguoiDung> hocVien = adminUserService.hocVienTrongKhoa(courseId);

		MultiValueMap<String, String> tsQuiz = new LinkedMultiValueMap<>();
		tsQuiz.add("courseids[0]", String.valueOf(courseId));
		JsonNode dsQuiz = goiMoodle("mod_quiz_get_quizzes_by_courses", tsQuiz).path("quizzes");

		List<Cot> cot = new ArrayList<>();
		List<int[]> quiz = new ArrayList<>(); // [id, điểm tối đa]
		for (JsonNode q : dsQuiz) {
			cot.add(new Cot(giaiMa(q.path("name").asText("")), "tối đa " + q.path("grade").asInt() + " điểm"));
			quiz.add(new int[] { q.path("id").asInt(), q.path("grade").asInt() });
		}

		List<Dong> dong = new ArrayList<>();
		for (AdminUserService.NguoiDung hv : hocVien) {
			List<String> o = new ArrayList<>();
			double tong = 0;
			int soBaiCoDiem = 0;
			for (int[] q : quiz) {
				MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
				ts.add("quizid", String.valueOf(q[0]));
				ts.add("userid", String.valueOf(hv.id()));
				JsonNode r = goiMoodle("mod_quiz_get_user_best_grade", ts);
				if (r.path("hasgrade").asBoolean(false)) {
					double d = r.path("grade").asDouble(0);
					o.add(lamTron(d));
					tong += d;
					soBaiCoDiem++;
				} else {
					o.add("—");
				}
			}
			dong.add(new Dong(hv.id(), hv.hoTen(), hv.username(), o,
					soBaiCoDiem == 0 ? "chưa làm bài" : lamTron(tong / soBaiCoDiem)));
		}
		return new Bang("Điểm bài kiểm tra", "Điểm trung bình", cot, dong);
	}

	// ─────────────────────────────────────────────────────────────
	// 3. ĐIỂM DANH
	// ─────────────────────────────────────────────────────────────

	public Bang diemDanh(int courseId) throws Exception {
		List<AdminUserService.NguoiDung> hocVien = adminUserService.hocVienTrongKhoa(courseId);

		// Gộp mọi hoạt động điểm danh của khóa vào một bảng.
		List<JsonNode> buoi = new ArrayList<>();
		for (JsonNode hd : hoatDongDiemDanh(courseId)) {
			MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
			ts.add("attendanceid", String.valueOf(hd.path("instance").asInt()));
			for (JsonNode b : goiMoodle("mod_attendance_get_sessions", ts)) {
				buoi.add(b);
			}
		}
		buoi.sort((a, b) -> Long.compare(a.path("sessdate").asLong(), b.path("sessdate").asLong()));

		List<Cot> cot = new ArrayList<>();
		for (JsonNode b : buoi) {
			cot.add(new Cot(ngayGio(b.path("sessdate").asLong()), chuThuan(b.path("description").asText(""))));
		}

		List<Dong> dong = new ArrayList<>();
		for (AdminUserService.NguoiDung hv : hocVien) {
			List<String> o = new ArrayList<>();
			double diem = 0;
			double toiDa = 0;
			for (JsonNode b : buoi) {
				String kyHieu = "—";
				for (JsonNode l : b.path("attendance_log")) {
					if (l.path("studentid").asInt() != hv.id()) {
						continue;
					}
					for (JsonNode st : b.path("statuses")) {
						if (st.path("id").asText().equals(l.path("statusid").asText())) {
							kyHieu = st.path("acronym").asText("?");
							diem += st.path("grade").asDouble(0);
						}
					}
				}
				double max = 0;
				for (JsonNode st : b.path("statuses")) {
					max = Math.max(max, st.path("grade").asDouble(0));
				}
				toiDa += max;
				o.add(kyHieu);
			}
			dong.add(new Dong(hv.id(), hv.hoTen(), hv.username(), o,
					toiDa > 0 ? Math.round(diem * 100 / toiDa) + "%" : "—"));
		}
		return new Bang("Điểm danh", "Chuyên cần", cot, dong);
	}

	// ─────────────────────────────────────────────────────────────
	// XUẤT EXCEL
	// ─────────────────────────────────────────────────────────────

	public byte[] xuatExcel(Bang bang, String tenKhoa) throws Exception {
		try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			Sheet sheet = wb.createSheet(bang.tieuDe());

			Font dam = wb.createFont();
			dam.setBold(true);
			CellStyle kieuDau = wb.createCellStyle();
			kieuDau.setFont(dam);

			Row dauDe = sheet.createRow(0);
			o(dauDe, 0, bang.tieuDe() + " — " + tenKhoa, kieuDau);

			Row tieuDe = sheet.createRow(2);
			o(tieuDe, 0, "Họ tên", kieuDau);
			o(tieuDe, 1, "Tên đăng nhập", kieuDau);
			for (int i = 0; i < bang.cot().size(); i++) {
				o(tieuDe, i + 2, bang.cot().get(i).ten(), kieuDau);
			}
			o(tieuDe, bang.cot().size() + 2, bang.tenCotTongKet(), kieuDau);

			int r = 3;
			for (Dong d : bang.dong()) {
				Row row = sheet.createRow(r++);
				o(row, 0, d.hoTen(), null);
				o(row, 1, d.username(), null);
				for (int i = 0; i < d.o().size(); i++) {
					o(row, i + 2, d.o().get(i), null);
				}
				o(row, bang.cot().size() + 2, d.tongKet(), null);
			}

			sheet.setColumnWidth(0, 7000);
			sheet.setColumnWidth(1, 4000);
			for (int i = 0; i < bang.cot().size() + 1; i++) {
				sheet.setColumnWidth(i + 2, 3600);
			}

			wb.write(out);
			return out.toByteArray();
		}
	}

	private void o(Row row, int cot, String giaTri, CellStyle kieu) {
		Cell c = row.createCell(cot);
		c.setCellValue(giaTri == null ? "" : giaTri);
		if (kieu != null) {
			c.setCellStyle(kieu);
		}
	}

	// ─────────────────────────────────────────────────────────────
	// DÙNG CHUNG
	// ─────────────────────────────────────────────────────────────

	/** cmid -> tên bài, để đặt tiêu đề cột bảng tiến độ. */
	private Map<Integer, String> tenCacBai(int courseId) throws Exception {
		Map<Integer, String> ket = new LinkedHashMap<>();
		for (JsonNode muc : noiDungKhoa(courseId)) {
			for (JsonNode m : muc.path("modules")) {
				ket.put(m.path("id").asInt(), giaiMa(m.path("name").asText("")));
			}
		}
		return ket;
	}

	private List<JsonNode> hoatDongDiemDanh(int courseId) throws Exception {
		List<JsonNode> ket = new ArrayList<>();
		for (JsonNode muc : noiDungKhoa(courseId)) {
			for (JsonNode m : muc.path("modules")) {
				if ("attendance".equals(m.path("modname").asText())) {
					ket.add(m);
				}
			}
		}
		return ket;
	}

	private JsonNode noiDungKhoa(int courseId) throws Exception {
		MultiValueMap<String, String> ts = new LinkedMultiValueMap<>();
		ts.add("courseid", String.valueOf(courseId));
		return goiMoodle("core_course_get_contents", ts);
	}

	private JsonNode goiMoodle(String ham, MultiValueMap<String, String> thamSo) throws Exception {
		String url = moodleConfig.getBaseUrl() + "?wstoken=" + moodleConfig.getToken() + "&wsfunction=" + ham
				+ "&moodlewsrestformat=" + moodleConfig.getWsFormat();
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
		String phanHoi = restTemplate.postForObject(url, new HttpEntity<>(thamSo, headers), String.class);
		JsonNode r = objectMapper.readTree(phanHoi == null ? "{}" : phanHoi);
		if (r.has("exception")) {
			throw new IllegalStateException(
					"LMS từ chối (" + ham + "): " + r.path("message").asText(r.path("errorcode").asText("")));
		}
		return r;
	}

	private String lamTron(double d) {
		return d == Math.floor(d) ? String.valueOf((long) d) : String.format("%.1f", d);
	}

	private String ngayGio(long epoch) {
		return java.time.Instant.ofEpochSecond(epoch).atZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
				.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm"));
	}

	private String chuThuan(String html) {
		return html == null ? "" : html.replaceAll("<[^>]*>", " ").replace("&nbsp;", " ").replaceAll("\\s+", " ").trim();
	}

	private String giaiMa(String s) {
		return s == null ? ""
				: s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").replace("&lt;", "<")
						.replace("&gt;", ">");
	}
}
