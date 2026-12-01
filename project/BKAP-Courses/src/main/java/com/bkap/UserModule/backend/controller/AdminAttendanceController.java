package com.bkap.UserModule.backend.controller;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.bkap.UserModule.backend.service.AdminAttendanceService;
import com.bkap.UserModule.backend.service.AdminUserService;

/**
 * Tạo buổi điểm danh — /admin/diem-danh.
 *
 * Chọn khóa, chọn hoạt động điểm danh, rồi thêm buổi (một buổi hoặc lặp hằng
 * tuần). Học viên tự điểm danh ở trang học bên buni.
 */
@Controller
@RequestMapping("/admin/diem-danh")
public class AdminAttendanceController {

	@Autowired
	private AdminUserService adminUserService;

	@Autowired
	private AdminAttendanceService adminAttendanceService;

	@GetMapping
	public String trang(@RequestParam(name = "courseId", required = false) Integer courseId,
			@RequestParam(name = "attendanceId", required = false) Integer attendanceId, Model model) throws Exception {

		List<AdminUserService.KhoaHoc> khoa = adminUserService.danhSachKhoa();
		model.addAttribute("khoaHoc", khoa);

		Integer khoaDangChon = courseId != null ? courseId : (khoa.isEmpty() ? null : khoa.get(0).id());
		model.addAttribute("courseIdDaChon", khoaDangChon);

		if (khoaDangChon != null) {
			List<AdminAttendanceService.HoatDong> hoatDong = adminAttendanceService.hoatDongTrongKhoa(khoaDangChon);
			model.addAttribute("hoatDong", hoatDong);

			// Đổi khóa mà vẫn giữ attendanceId cũ thì sẽ xem nhầm buổi của khóa khác,
			// nên chỉ nhận attendanceId khi nó thuộc đúng khóa đang chọn.
			Integer dangChon = null;
			for (AdminAttendanceService.HoatDong hd : hoatDong) {
				if (attendanceId != null && hd.instance() == attendanceId) {
					dangChon = attendanceId;
				}
			}
			if (dangChon == null && !hoatDong.isEmpty()) {
				dangChon = hoatDong.get(0).instance();
			}
			model.addAttribute("attendanceIdDaChon", dangChon);

			if (dangChon != null) {
				model.addAttribute("buoi", adminAttendanceService.danhSachBuoi(dangChon));
			}
		}
		return "admin/diem-danh/trang";
	}

	@PostMapping("/tao-hoat-dong")
	public String taoHoatDong(@RequestParam int courseId, @RequestParam(required = false) String ten,
			RedirectAttributes ra) {
		try {
			int id = adminAttendanceService.taoHoatDong(courseId, ten);
			ra.addFlashAttribute("flashOk", "Đã tạo hoạt động điểm danh trong khóa.");
			return "redirect:/admin/diem-danh?courseId=" + courseId + "&attendanceId=" + id;
		} catch (Exception e) {
			ra.addFlashAttribute("flashErr", e.getMessage());
			return "redirect:/admin/diem-danh?courseId=" + courseId;
		}
	}

	@PostMapping("/tao-buoi")
	public String taoBuoi(@RequestParam int courseId, @RequestParam int attendanceId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime batDau,
			@RequestParam int soPhut, @RequestParam(required = false) String moTa,
			@RequestParam(defaultValue = "1") int soTuan, RedirectAttributes ra) {
		try {
			int da = adminAttendanceService.taoBuoi(attendanceId, batDau, soPhut, moTa, soTuan);
			ra.addFlashAttribute("flashOk",
					da == 1 ? "Đã tạo 1 buổi điểm danh." : "Đã tạo " + da + " buổi, mỗi tuần một buổi.");
		} catch (Exception e) {
			ra.addFlashAttribute("flashErr", e.getMessage());
		}
		return "redirect:/admin/diem-danh?courseId=" + courseId + "&attendanceId=" + attendanceId;
	}

	@PostMapping("/xoa-buoi")
	public String xoaBuoi(@RequestParam int courseId, @RequestParam int attendanceId, @RequestParam int sessionId,
			RedirectAttributes ra) {
		try {
			adminAttendanceService.xoaBuoi(sessionId);
			ra.addFlashAttribute("flashOk", "Đã xóa buổi điểm danh.");
		} catch (Exception e) {
			ra.addFlashAttribute("flashErr", e.getMessage());
		}
		return "redirect:/admin/diem-danh?courseId=" + courseId + "&attendanceId=" + attendanceId;
	}
}
