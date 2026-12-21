package com.zhixing.user.service;

import com.zhixing.common.exception.BizException;
import com.zhixing.common.security.JwtService;
import com.zhixing.user.domain.UserAccount;
import com.zhixing.user.repo.UserAccountRepository;
import com.zhixing.user.web.dto.AdminUserVO;
import com.zhixing.user.web.dto.LoginVO;
import com.zhixing.user.web.dto.UserVO;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuthService {

    private final UserAccountRepository repository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserAccountRepository repository, JwtService jwtService,
                       PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
    }

    public LoginVO login(String phone, String rawPassword) {
        UserAccount user = repository.findByPhone(phone)
                .orElseThrow(() -> BizException.unauthorized("账号或密码错误"));
        if (!passwordEncoder.matches(rawPassword, user.getPassword())) {
            throw BizException.unauthorized("账号或密码错误");
        }
        String token = jwtService.issue(user.getId(), user.getName(), user.getRole());
        return new LoginVO(token, user.getId(), user.getName(), user.getRole());
    }

    public UserVO profile(long userId) {
        UserAccount user = repository.findById(userId)
                .orElseThrow(() -> BizException.notFound("用户不存在"));
        return new UserVO(user.getId(), user.getPhone(), user.getName(), user.getRole());
    }

    /** 管理端用户列表：手机号中间四位打码。 */
    public List<AdminUserVO> adminUsers() {
        return repository.findAll(Sort.by("id")).stream()
                .map(user -> new AdminUserVO(user.getId(), mask(user.getPhone()), user.getName(),
                        user.getRole(), user.getCreateTime()))
                .toList();
    }

    private static String mask(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}