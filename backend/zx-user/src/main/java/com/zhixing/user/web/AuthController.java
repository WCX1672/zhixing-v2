package com.zhixing.user.web;

import com.zhixing.common.security.AdminGuard;
import com.zhixing.common.security.UserContext;
import com.zhixing.common.web.Result;
import com.zhixing.user.service.AuthService;
import com.zhixing.user.web.dto.AdminUserVO;
import com.zhixing.user.web.dto.LoginRequest;
import com.zhixing.user.web.dto.LoginVO;
import com.zhixing.user.web.dto.UserVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/auth/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(authService.login(request.phone(), request.password()));
    }

    @GetMapping("/users/me")
    public Result<UserVO> me() {
        return Result.ok(authService.profile(UserContext.userId()));
    }

    // ---------- 管理端 ----------

    @GetMapping("/users/admin/list")
    public Result<List<AdminUserVO>> adminUsers() {
        AdminGuard.requireAdmin();
        return Result.ok(authService.adminUsers());
    }
}