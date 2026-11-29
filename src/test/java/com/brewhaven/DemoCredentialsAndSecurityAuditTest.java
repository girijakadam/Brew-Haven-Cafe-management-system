package com.brewhaven;

import com.brewhaven.config.DataLoader;
import com.brewhaven.controller.AdminController;
import com.brewhaven.controller.AuthController;
import com.brewhaven.dto.AuthRequest;
import com.brewhaven.dto.AuthResponse;
import com.brewhaven.dto.RegisterRequest;
import com.brewhaven.entity.Role;
import com.brewhaven.entity.User;
import com.brewhaven.repository.CafeTableRepository;
import com.brewhaven.repository.CategoryRepository;
import com.brewhaven.repository.MenuItemRepository;
import com.brewhaven.repository.UserRepository;
import com.brewhaven.security.JwtTokenProvider;
import com.brewhaven.security.UserPrincipal;
import com.brewhaven.service.AuthService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DemoCredentialsAndSecurityAuditTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private AuthController authController;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private MenuItemRepository menuItemRepository;

    @Autowired
    private CafeTableRepository cafeTableRepository;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("1. Customer demo login works with customer@brewhaven.com and customer123")
    void testCustomerDemoLogin() {
        AuthRequest request = new AuthRequest("customer@brewhaven.com", "customer123");
        AuthResponse response = authService.login(request);

        assertNotNull(response);
        assertNotNull(response.getToken());
        assertEquals("ROLE_CUSTOMER", response.getRole());
        assertEquals("customer@brewhaven.com", response.getEmail());
    }

    @Test
    @DisplayName("2. Staff demo login works with staff@brewhaven.com and staff123")
    void testStaffDemoLogin() {
        AuthRequest request = new AuthRequest("staff@brewhaven.com", "staff123");
        AuthResponse response = authService.login(request);

        assertNotNull(response);
        assertNotNull(response.getToken());
        assertEquals("ROLE_STAFF", response.getRole());
        assertEquals("staff@brewhaven.com", response.getEmail());
    }

    @Test
    @DisplayName("3. Admin demo login works with admin@brewhaven.com and admin123")
    void testAdminDemoLogin() {
        AuthRequest request = new AuthRequest("admin@brewhaven.com", "admin123");
        AuthResponse response = authService.login(request);

        assertNotNull(response);
        assertNotNull(response.getToken());
        assertEquals("ROLE_ADMIN", response.getRole());
        assertEquals("admin@brewhaven.com", response.getEmail());
    }

    @Test
    @DisplayName("4. Each demo account receives the correct role in database")
    void testDemoAccountRolesInDatabase() {
        User customer = userRepository.findByEmail("customer@brewhaven.com")
                .orElseThrow(() -> new AssertionError("Customer demo account not found"));
        assertEquals(Role.ROLE_CUSTOMER, customer.getRole());
        assertTrue(passwordEncoder.matches("customer123", customer.getPassword()));
        assertTrue(customer.getPassword().startsWith("$2a$") || customer.getPassword().startsWith("$2b$"));

        User staff = userRepository.findByEmail("staff@brewhaven.com")
                .orElseThrow(() -> new AssertionError("Staff demo account not found"));
        assertEquals(Role.ROLE_STAFF, staff.getRole());
        assertTrue(passwordEncoder.matches("staff123", staff.getPassword()));
        assertTrue(staff.getPassword().startsWith("$2a$") || staff.getPassword().startsWith("$2b$"));

        User admin = userRepository.findByEmail("admin@brewhaven.com")
                .orElseThrow(() -> new AssertionError("Admin demo account not found"));
        assertEquals(Role.ROLE_ADMIN, admin.getRole());
        assertTrue(passwordEncoder.matches("admin123", admin.getPassword()));
        assertTrue(admin.getPassword().startsWith("$2a$") || admin.getPassword().startsWith("$2b$"));
    }

    @Test
    @DisplayName("5. Customer cannot access staff or admin APIs (403 Forbidden)")
    void testCustomerCannotAccessStaffOrAdminApis() throws Exception {
        String customerToken = authService.login(new AuthRequest("customer@brewhaven.com", "customer123")).getToken();

        // Customer attempts to access staff order queue
        mockMvc.perform(get("/api/orders/active")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // Customer attempts to access admin statistics
        mockMvc.perform(get("/api/admin/stats")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("6. Staff cannot access admin APIs (403 Forbidden)")
    void testStaffCannotAccessAdminApis() throws Exception {
        String staffToken = authService.login(new AuthRequest("staff@brewhaven.com", "staff123")).getToken();

        // Staff can access staff order queue (200 OK)
        mockMvc.perform(get("/api/orders/active")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk());

        // Staff attempts to access admin statistics (403 Forbidden)
        mockMvc.perform(get("/api/admin/stats")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("7. Admin permissions continue working for both staff and admin APIs")
    void testAdminPermissions() throws Exception {
        String adminToken = authService.login(new AuthRequest("admin@brewhaven.com", "admin123")).getToken();

        // Admin can access admin stats
        mockMvc.perform(get("/api/admin/stats")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // Admin can access staff order queue
        mockMvc.perform(get("/api/orders/active")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("8. Normal customer registration and login remain functional")
    void testNormalCustomerRegistrationAndLogin() {
        String uniqueSuffix = String.valueOf(System.nanoTime()).substring(6);
        RegisterRequest regReq = new RegisterRequest();
        regReq.setName("Regular Tester " + uniqueSuffix);
        regReq.setPhone("91" + uniqueSuffix.substring(0, 8));
        regReq.setPassword("regularPass123");
        regReq.setEmail("regular" + uniqueSuffix + "@example.com");

        AuthResponse regResp = authService.register(regReq);
        assertNotNull(regResp);
        assertNotNull(regResp.getToken());
        assertEquals("ROLE_CUSTOMER", regResp.getRole());

        // Login using email
        AuthRequest loginReq = new AuthRequest("regular" + uniqueSuffix + "@example.com", "regularPass123");
        AuthResponse loginResp = authService.login(loginReq);
        assertNotNull(loginResp);
        assertEquals(regResp.getId(), loginResp.getId());
    }

    @Test
    @DisplayName("9. Demo accounts remain available after restart and passwords are NOT reset")
    void testDemoAccountsPreservedAcrossRestart() {
        // Change customer demo password manually
        User customer = userRepository.findByEmail("customer@brewhaven.com").orElseThrow();
        String customHashedPassword = passwordEncoder.encode("customPassChanged#999");
        customer.setPassword(customHashedPassword);
        userRepository.save(customer);

        long initialUserCount = userRepository.count();

        // Simulate DataLoader restart in demo mode
        MockEnvironment demoEnv = new MockEnvironment();
        demoEnv.setProperty("app.demo.mode", "true");

        DataLoader demoLoader = new DataLoader(
                userRepository,
                categoryRepository,
                menuItemRepository,
                cafeTableRepository,
                passwordEncoder,
                dataSource,
                demoEnv
        );
        ReflectionTestUtils.setField(demoLoader, "demoMode", true);
        ReflectionTestUtils.setField(demoLoader, "seedDemoUsers", true);

        demoLoader.run();

        // User count unchanged
        assertEquals(initialUserCount, userRepository.count(), "Demo accounts must not be duplicated");

        // Custom password was NOT overwritten by restart
        User refreshedCustomer = userRepository.findByEmail("customer@brewhaven.com").orElseThrow();
        assertTrue(passwordEncoder.matches("customPassChanged#999", refreshedCustomer.getPassword()),
                "User password must not be overwritten on application restart");
    }

    @Test
    @DisplayName("10. Demo accounts are NOT automatically created in normal production mode")
    void testDemoAccountsNotCreatedInProductionMode() {
        userRepository.deleteAll();
        assertEquals(0, userRepository.count());

        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");

        DataLoader prodLoader = new DataLoader(
                userRepository,
                categoryRepository,
                menuItemRepository,
                cafeTableRepository,
                passwordEncoder,
                dataSource,
                prodEnv
        );
        ReflectionTestUtils.setField(prodLoader, "demoMode", false);
        ReflectionTestUtils.setField(prodLoader, "seedDemoUsers", false);
        ReflectionTestUtils.setField(prodLoader, "initialAdminEmail", "prodadmin@brewhaven.com");
        ReflectionTestUtils.setField(prodLoader, "initialAdminPassword", "SecureProd#2026");

        prodLoader.run();

        assertFalse(userRepository.existsByEmail("customer@brewhaven.com"),
                "Demo customer must not be created in production mode");
        assertFalse(userRepository.existsByEmail("staff@brewhaven.com"),
                "Demo staff must not be created in production mode");
    }

    @Test
    @DisplayName("11. Demo config endpoint never exposes passwords or hashes")
    void testDemoConfigEndpointSecurity() throws Exception {
        mockMvc.perform(get("/api/auth/demo-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demoMode").exists())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwords").doesNotExist())
                .andExpect(jsonPath("$.hash").doesNotExist())
                .andExpect(jsonPath("$.hashes").doesNotExist())
                .andExpect(jsonPath("$.adminPassword").doesNotExist())
                .andExpect(jsonPath("$.staffPassword").doesNotExist())
                .andExpect(jsonPath("$.customerPassword").doesNotExist());
    }
}
