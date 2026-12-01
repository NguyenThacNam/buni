package com.bkap.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Cookie đưa người đã đăng nhập ở trang chủ vào thẳng khu quản trị.
 *
 * Trang học viên nhận diện bằng vé JWT trong localStorage, khu /admin lại là
 * trang do máy chủ dựng nên chỉ nhận được cookie. Hai cơ chế khác nhau nên
 * trước đây vào /admin phải gõ mật khẩu lần nữa.
 *
 * Các chốt an toàn:
 * <ul>
 * <li><b>HttpOnly</b> — JavaScript không đọc được, nên kể cả có mã độc chèn vào
 * trang cũng không lấy được vé quản trị.</li>
 * <li><b>SameSite=Lax</b> — trang web khác không mượn được cookie này để gọi
 * thay người dùng.</li>
 * <li><b>Path=/admin</b> — chỉ gửi kèm khi vào khu quản trị, không lẫn vào mọi
 * lời gọi API khác.</li>
 * <li><b>Secure khi chạy HTTPS</b> — chỉ truyền trên kết nối đã mã hóa. Lúc chạy
 * localhost thì bỏ cờ này, nếu không trình duyệt loại bỏ cookie.</li>
 * </ul>
 *
 * Cookie chỉ được cấp cho tài khoản là quản trị viên bên LMS, và các form trong
 * khu quản trị vẫn có mã chống giả mạo (CSRF) như cũ.
 */
@Component
public class AdminCookie {

	public static final String TEN = "buni_quan_tri";

	private static final String DUONG_DAN = "/admin";

	@Autowired
	private JwtUtil jwtUtil;

	/** Gắn vé quản trị vào phản hồi đăng nhập. */
	public void cap(HttpServletRequest req, HttpServletResponse res, String username) {
		ResponseCookie c = ResponseCookie.from(TEN, jwtUtil.taoVeQuanTri(username)).httpOnly(true)
				.secure(req.isSecure()).sameSite("Lax").path(DUONG_DAN).maxAge(8 * 60 * 60).build();
		res.addHeader("Set-Cookie", c.toString());
	}

	/** Xóa vé, dùng khi đăng xuất. */
	public void xoa(HttpServletRequest req, HttpServletResponse res) {
		ResponseCookie c = ResponseCookie.from(TEN, "").httpOnly(true).secure(req.isSecure()).sameSite("Lax")
				.path(DUONG_DAN).maxAge(0).build();
		res.addHeader("Set-Cookie", c.toString());
	}

	/** Tên đăng nhập trong cookie của request, hoặc null nếu không có/không hợp lệ. */
	public String doc(HttpServletRequest req) {
		if (req.getCookies() == null) {
			return null;
		}
		for (jakarta.servlet.http.Cookie c : req.getCookies()) {
			if (TEN.equals(c.getName())) {
				return jwtUtil.docVeQuanTri(c.getValue());
			}
		}
		return null;
	}
}
