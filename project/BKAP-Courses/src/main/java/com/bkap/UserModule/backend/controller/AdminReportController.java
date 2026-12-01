package com.bkap.UserModule.backend.controller;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.bkap.UserModule.backend.service.AdminReportService;
import com.bkap.UserModule.backend.service.AdminUserService;

/**
 * Báo cáo theo dõi lớp — /admin/bao-cao.
 *
 * Ba bảng: tiến độ học, điểm bài kiểm tra, điểm danh. Bảng nào cũng xuất được
 * Excel để gửi cho giáo viên hoặc quản lý.
 */
@Controller
@RequestMapping("/admin/bao-cao")
public class AdminReportController {

	private static final MediaType XLSX = MediaType
			.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

	@Autowired
	private AdminUserService adminUserService;

	@Autowired
	private AdminReportService adminReportService;

	@GetMapping
	public String trang(@RequestParam(name = "courseId", required = false) Integer courseId,
			@RequestParam(name = "loai", defaultValue = "tien-do") String loai, Model model) throws Exception {

		List<AdminUserService.KhoaHoc> khoa = adminUserService.danhSachKhoa();
		model.addAttribute("khoaHoc", khoa);
		model.addAttribute("loai", loai);

		Integer dangChon = courseId != null ? courseId : (khoa.isEmpty() ? null : khoa.get(0).id());
		model.addAttribute("courseIdDaChon", dangChon);

		if (dangChon != null) {
			try {
				model.addAttribute("bang", layBang(loai, dangChon));
			} catch (Exception e) {
				model.addAttribute("flashErr", e.getMessage());
			}
		}
		return "admin/bao-cao/trang";
	}

	@GetMapping("/xuat.xlsx")
	public ResponseEntity<byte[]> xuat(@RequestParam int courseId,
			@RequestParam(name = "loai", defaultValue = "tien-do") String loai) throws Exception {

		String tenKhoa = adminUserService.danhSachKhoa().stream().filter(k -> k.id() == courseId)
				.map(AdminUserService.KhoaHoc::ten).findFirst().orElse("Khóa " + courseId);

		AdminReportService.Bang bang = layBang(loai, courseId);
		byte[] file = adminReportService.xuatExcel(bang, tenKhoa);

		// Tên file có dấu tiếng Việt nên phải khai filename* theo RFC 5987, không thì
		// trình duyệt tải về thành chuỗi ký tự lạ.
		String ten = URLEncoder.encode(bang.tieuDe() + " - " + tenKhoa + ".xlsx", StandardCharsets.UTF_8).replace("+",
				"%20");
		HttpHeaders h = new HttpHeaders();
		h.setContentType(XLSX);
		h.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + ten);
		return new ResponseEntity<>(file, h, org.springframework.http.HttpStatus.OK);
	}

	private AdminReportService.Bang layBang(String loai, int courseId) throws Exception {
		return switch (loai) {
		case "diem" -> adminReportService.diem(courseId);
		case "diem-danh" -> adminReportService.diemDanh(courseId);
		default -> adminReportService.tienDo(courseId);
		};
	}
}
