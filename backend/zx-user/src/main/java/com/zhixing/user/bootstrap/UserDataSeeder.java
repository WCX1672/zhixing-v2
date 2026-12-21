package com.zhixing.user.bootstrap;

import com.zhixing.user.domain.UserAccount;
import com.zhixing.user.repo.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 本地开发用账号。生产环境应由运营后台创建，不在此注入。
 */
@Component
public class UserDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(UserDataSeeder.class);
    private static final String DEFAULT_PASSWORD = "123456";

    private final UserAccountRepository repository;
    private final PasswordEncoder passwordEncoder;

    public UserDataSeeder(UserAccountRepository repository, PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        repository.save(build("13800000001", "学员小杰", "STUDENT"));
        repository.save(build("13900000001", "讲师阿涛", "TEACHER"));
        log.info("已初始化演示账号：13800000001 / {}", DEFAULT_PASSWORD);
    }

    private UserAccount build(String phone, String name, String role) {
        UserAccount account = new UserAccount();
        account.setPhone(phone);
        account.setName(name);
        account.setRole(role);
        account.setPassword(passwordEncoder.encode(DEFAULT_PASSWORD));
        return account;
    }
}