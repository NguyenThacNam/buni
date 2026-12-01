package com.bkap.UserModule.backend.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.bkap.UserModule.backend.service.AdminUserService;
import com.bkap.UserModule.backend.service.NhapTaiKhoanService;

/**
 * Quản lý học viên — /admin/hoc-vien.
 *
 * Mọi thao tác ghi thẳng sang LMS, buni không giữ bản sao nào. Nằm dưới /admin
 * nên đã có sẵn đăng nhập, quyền ADMIN và CSRF từ WebConfiguration.
 */
@Controller
@RequestMapping("/admin/hoc-vien")
public class AdminStudentController {

	@Autowired
	private AdminUserService adminUserService;

	@Autowired
	private NhapTaiKhoanService nhapTaiKhoanService;

	@GetMapping
	public String danhSach(@RequestParam(name = "q", required = false) String tuKhoa, Model model) throws Exception {
		model.addAttribute("tuKhoa", tuKhoa == null ? "" : tuKhoa);
		model.addAttribute("danhSach", adminUserService.danhSachNguoiDung(tuKhoa));
		return "admin/hoc-vien/danh-sach";
	}

	@GetMapping("/{id}")
	public String chiTiet(@PathVariable int id, Model model) throws Exception {
		AdminUserService.NguoiDung nd = adminUserService.chiTiet(id);
		if (nd == null) {
			return "redirect:/admin/hoc-vien";
		}
		model.addAttribute("hv", nd);
		return "admin/hoc-vien/chi-tiet";
	}

	@PostMapping("/{id}/sua")
	public String sua(@PathVariable int id, @RequestParam String ho, @RequestParam String ten,
			@RequestParam String email, @RequestParam(required = false) String dienThoai, RedirectAttributes ra) {
		try {
			adminUserService.capNhat(id, ho, ten, email, dienThoai);
			ra.addFlashAttribute("flashOk", "Đã lưu thông tin học viên.");
		} catch (Exception e) {
			ra.addFlashAttribute("flashErr", e.getMessage());
		}
		return "redirect:/admin/hoc-vien/" + id;
	}

	@PostMapping("/{id}/mat-khau")
	public String datLaiMatKhau(@PathVariable int id, @RequestParam String matKhauMoi, RedirectAttributes ra) {
		// Kiểm tra ngay tại buni để báo lỗi rõ ràng; Moodle cũng kiểm lần nữa nhưng
		// chỉ trả về một câu chung chung bằng tiếng Anh.
		String loi = nhapTaiKhoanService.kiemTraMatKhau(matKhauMoi);
		if (loi != null) {
			ra.addFlashAttribute("flashErr", loi);
			return "redirect:/admin/hoc-vien/" + id;
		}
		try {
			adminUserService.datLaiMatKhau(id, matKhauMoi);
			// KHÔNG ghi mật khẩu vào flash hay log: nó đi qua máy chủ và nằm lại trong
			// file log thì việc đặt mật khẩu mạnh cũng thành vô nghĩa.
			ra.addFlashAttribute("flashOk", "Đã đặt lại mật khẩu. Nhớ báo cho học viên.");
		} catch (Exception e) {
			ra.addFlashAttribute("flashErr", e.getMessage());
		}
		return "redirect:/admin/hoc-vien/" + id;
	}

	@PostMapping("/{id}/khoa")
	public String doiTrangThai(@PathVariable int id, @RequestParam boolean khoa, RedirectAttributes ra) {
		try {
			adminUserService.doiTrangThaiKhoa(id, khoa);
			ra.addFlashAttribute("flashOk", khoa ? "Đã khóa tài khoản. Học viên không đăng nhập được nữa."
					: "Đã mở khóa tài khoản.");
		} catch (Exception e) {
			ra.addFlashAttribute("flashErr", e.getMessage());
		}
		return "redirect:/admin/hoc-vien/" + id;
	}
}
