package com.bkap.config;

import java.io.IOException;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Cho người đã đăng nhập ở trang chủ vào thẳng khu quản trị bằng cookie vé quản
 * trị, khỏi gõ mật khẩu lần hai.
 *
 * Chạy TRƯỚC chuỗi đăng nhập bằng form của khu /admin. Không có cookie, hoặc
 * cookie hỏng/hết hạn, thì filter đứng yên và mọi thứ diễn ra như cũ: Spring
 * Security đá về /admin/login.
 *
 * Vé chỉ cấp cho quản trị viên LMS (xem LoginController), nên tới được đây là
 * gán thẳng quyền ADMIN. Nếu người đó bị gỡ quyền bên LMS thì vé cũ vẫn chạy
 * tới khi hết hạn 8 giờ — chấp nhận được, đổi lại không phải hỏi LMS mỗi lần
 * mở một trang quản trị.
 */
@Component
public class AdminCookieFilter extends OncePerRequestFilter {

	@Autowired
	private AdminCookie adminCookie;

	@Override
	protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
			throws ServletException, IOException {

		if (SecurityContextHolder.getContext().getAuthentication() == null) {
			String username = adminCookie.doc(req);
			if (username != null) {
				UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(username, null,
						List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
				SecurityContextHolder.getContext().setAuthentication(auth);
			}
		}
		chain.doFilter(req, res);
	}
}
