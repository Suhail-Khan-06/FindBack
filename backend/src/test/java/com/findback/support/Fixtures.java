package com.findback.support;

import com.findback.auth.UserPrincipal;
import com.findback.report.Category;
import com.findback.report.ItemColor;
import com.findback.report.ReportDtos.ReportDetail;
import com.findback.report.ReportForm;
import com.findback.report.ReportService;
import com.findback.report.ReportType;
import com.findback.user.Role;
import com.findback.user.User;
import com.findback.user.UserRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Builders for test data, going through the real services so invariants are respected. */
@TestComponent
public class Fixtures {

    public static final String PASSWORD = "password123";
    /** Low-cost hash keeps tests fast; BCrypt verification reads the cost from the hash itself. */
    private static final String PASSWORD_HASH = new BCryptPasswordEncoder(4).encode(PASSWORD);
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    private final UserRepository users;
    private final ReportService reportService;

    public Fixtures(UserRepository users, ReportService reportService) {
        this.users = users;
        this.reportService = reportService;
    }

    public User user(String displayName) {
        String email = displayName.toLowerCase().replace(' ', '.') + SEQUENCE.incrementAndGet() + "@example.edu";
        return users.save(new User(email, PASSWORD_HASH, displayName, Role.USER));
    }

    public User admin(String displayName) {
        String email = "admin" + SEQUENCE.incrementAndGet() + "@example.edu";
        return users.save(new User(email, PASSWORD_HASH, displayName, Role.ADMIN));
    }

    public static UserPrincipal principal(User user) {
        return UserPrincipal.from(user);
    }

    public static RequestPostProcessor as(User user) {
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .user(UserPrincipal.from(user));
    }

    public static ReportFormBuilder form(String title) {
        return new ReportFormBuilder(title);
    }

    public ReportDetail lost(User owner, ReportFormBuilder form) {
        return reportService.create(ReportType.LOST, form.build(), principal(owner));
    }

    public ReportDetail found(User owner, ReportFormBuilder form) {
        if (form.question == null) {
            form.question("What is distinctive about it?");
        }
        return reportService.create(ReportType.FOUND, form.build(), principal(owner));
    }

    public static final class ReportFormBuilder {
        private final String title;
        private Category category = Category.WALLETS;
        private String brand;
        private ItemColor color;
        private String description = "A plain item with no further details.";
        private String location = "LIBRARY";
        private LocalDate date = LocalDate.now().minusDays(1);
        private LocalTime time = LocalTime.of(14, 0);
        private String question;
        private String privateNotes;

        ReportFormBuilder(String title) {
            this.title = title;
        }

        public ReportFormBuilder category(Category value) { this.category = value; return this; }
        public ReportFormBuilder brand(String value) { this.brand = value; return this; }
        public ReportFormBuilder color(ItemColor value) { this.color = value; return this; }
        public ReportFormBuilder description(String value) { this.description = value; return this; }
        public ReportFormBuilder location(String value) { this.location = value; return this; }
        public ReportFormBuilder date(LocalDate value) { this.date = value; return this; }
        public ReportFormBuilder time(LocalTime value) { this.time = value; return this; }
        public ReportFormBuilder question(String value) { this.question = value; return this; }
        public ReportFormBuilder privateNotes(String value) { this.privateNotes = value; return this; }

        public ReportForm build() {
            return new ReportForm(title, category, brand, color, description, location, null, date, time, question,
                    privateNotes);
        }
    }
}
