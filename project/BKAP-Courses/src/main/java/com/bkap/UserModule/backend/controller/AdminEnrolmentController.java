package com.bkap.UserModule.backend.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.bkap.UserModule.backend.service.AdminUserService;
import com.bkap.UserModule.backend.service.IMoodleService;

/**
 * Ghi danh học viên vào khóa — /admin/ghi-danh.
 *
 * Chọn khóa rồi thêm hoặc gỡ từng người. Gỡ ghi danh KHÔNG xóa bài làm và điểm:
 * ghi danh lại là thấy lại như cũ.
 */
@Controller
@RequestMapping("/admin/ghi-danh")
public class AdminEnrolmentController {

	@Autowired
	private AdminUserService adminUserService;

	@Autowired
	private IMoodleService moodleService;

	@GetMapping
	public String trang(@RequestParam(name = "courseId", required = false) Integer courseId, Model model)
			throws Exception {
		List<AdminUserService.KhoaHoc> khoa = adminUserService.danhSachKhoa();
		model.addAttribute("khoaHoc", khoa);

		// Vào trang lần đầu thì mở sẵn khóa đầu tiên, đỡ một lần bấm.
		Integer dangChon = courseId != null ? courseId : (khoa.isEmpty() ? null : khoa.get(0).id());
		model.addAttribute("courseIdDaChon", dangChon);

		if (dangChon != null) {
			List<AdminUserService.NguoiDung> trongKhoa = adminUserService.hocVienTrongKhoa(dangChon);
			model.addAttribute("trongKhoa", trongKhoa);

			// Người chưa có trong khóa, để chọn thêm vào.
			List<Integer> daCo = trongKhoa.stream().map(AdminUserService.NguoiDung::id).toList();
			model.addAttribute("chuaCo",
					adminUserService.danhSachNguoiDung(null).stream().filter(n -> !daCo.contains(n.id())).toList());
		}
		return "admin/ghi-danh/trang";
	}

	@PostMapping("/them")
	public String them(@RequestParam int courseId, @RequestParam List<Integer> userIds, RedirectAttributes ra) {
		// enrolUserToCourse trả null KHI THÀNH CÔNG — đó là kiểu trả lời của Moodle
		// cho enrol_manual_enrol_users. Có chuỗi trả về nghĩa là Moodle báo lỗi.
		int xong = 0;
		int hong = 0;
		for (Integer uid : userIds) {
			if (moodleService.enrolUserToCourse(courseId, uid) == null) {
				xong++;
			} else {
				hong++;
			}
		}
		ra.addFlashAttribute("flashOk", "Đã ghi danh " + xong + " học viên vào khóa.");
		if (hong > 0) {
			ra.addFlashAttribute("flashErr", hong + " học viên ghi danh không thành công. Xem log máy chủ.");
		}
		return "redirect:/admin/ghi-danh?courseId=" + courseId;
	}

	@PostMapping("/go")
	public String go(@RequestParam int courseId, @RequestParam int userId, RedirectAttributes ra) {
		if (moodleService.unenrolUserFromCourse(courseId, userId)) {
			ra.addFlashAttribute("flashOk", "Đã gỡ học viên khỏi khóa. Bài làm và điểm vẫn được giữ.");
		} else {
			ra.addFlashAttribute("flashErr", "Không gỡ được học viên này. Xem log máy chủ để biết lý do.");
		}
		return "redirect:/admin/ghi-danh?courseId=" + courseId;
	}
}
