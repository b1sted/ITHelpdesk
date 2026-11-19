package ru.basted.ithelpdesk.core.config;

import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import ru.basted.ithelpdesk.department.entity.Department;
import ru.basted.ithelpdesk.department.repository.DepartmentRepository;
import ru.basted.ithelpdesk.user.entity.User;
import ru.basted.ithelpdesk.user.entity.UserRole;
import ru.basted.ithelpdesk.user.repository.UserRepository;

@Component
public class DBInitializer implements ApplicationRunner {
    private static final Logger LOGGER = LoggerFactory.getLogger(DBInitializer.class);
    private static final String DEFAULT_DEPARTMENT = "IT Service Desk";
    private static final String DEFAULT_ADMIN_FULL_NAME = "Главный администратор";
    private static final String DEVELOPMENT_ADMIN_PASSWORD = "Admin2024!";

    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;
    private final String adminFullName;
    private final boolean seedEnabled;
    private final boolean strictSecrets;

    public DBInitializer(
            DepartmentRepository departmentRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.seed.admin-email:admin@company.ru}") String adminEmail,
            @Value("${app.seed.admin-password:Admin2024!}") String adminPassword,
            @Value("${app.seed.admin-full-name:}") String adminFullName,
            @Value("${app.seed.enabled:true}") boolean seedEnabled,
            @Value("${app.security.strict-secrets:false}") boolean strictSecrets
    ) {
        this.departmentRepository = departmentRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail.trim().toLowerCase(Locale.ROOT);
        this.adminPassword = adminPassword;
        this.adminFullName = adminFullName.isBlank() ? DEFAULT_ADMIN_FULL_NAME : adminFullName;
        this.seedEnabled = seedEnabled;
        this.strictSecrets = strictSecrets;
    }

    @Override
    @Transactional
    public void run(@NonNull ApplicationArguments args) {
        if (!seedEnabled) {
            LOGGER.info("Создание стартовой учётной записи администратора отключено");
            return;
        }
        seedAdmin();
    }

    private void seedAdmin() {
        if (userRepository.existsByEmailIgnoreCase(adminEmail)) {
            return;
        }

        if (DEVELOPMENT_ADMIN_PASSWORD.equals(adminPassword)) {
            if (strictSecrets) {
                throw new IllegalStateException(
                        "Нельзя создавать администратора с паролем для локальной разработки. "
                                + "Задайте переменную окружения ADMIN_PASSWORD"
                );
            }
            LOGGER.warn("Создаётся администратор с паролем для локальной разработки. "
                    + "В рабочем окружении задайте ADMIN_PASSWORD");
        }

        Department department = departmentRepository.findByName(DEFAULT_DEPARTMENT)
                .or(departmentRepository::findFirstByOrderByIdAsc)
                .orElseThrow(() -> new IllegalStateException(
                        "Не найден ни один департамент для стартовой учётной записи администратора"
                ));

        User admin = new User();
        admin.setFullName(adminFullName);
        admin.setEmail(adminEmail);
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setRole(UserRole.ADMIN);
        admin.setDepartment(department);
        userRepository.save(admin);
    }
}
