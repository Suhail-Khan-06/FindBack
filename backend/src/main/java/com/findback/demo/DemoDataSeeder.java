package com.findback.demo;

import com.findback.auth.UserPrincipal;
import com.findback.claim.ClaimDtos.SubmitClaim;
import com.findback.claim.ClaimService;
import com.findback.claim.ConversationService;
import com.findback.config.FindBackProperties;
import com.findback.moderation.FlagReason;
import com.findback.moderation.ModerationService;
import com.findback.report.Category;
import com.findback.report.ItemColor;
import com.findback.report.ReportForm;
import com.findback.report.ReportService;
import com.findback.report.ReportType;
import com.findback.user.Role;
import com.findback.user.User;
import com.findback.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Seeds a fictional campus community when {@code findback.demo.seed=true} and the database has no users.
 *
 * <p>Deterministic content; dates are relative to the day the seed runs so the demo always looks current.
 * Everything goes through the real services, so matching, notifications, claims and the audit trail are
 * produced exactly as they would be for real users. All people, items and events are fictional.
 */
@Component
@Order(10)
@ConditionalOnProperty(name = "findback.demo.seed", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    public static final String DEMO_PASSWORD = "findback-demo";
    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final ReportService reports;
    private final ClaimService claims;
    private final ConversationService conversations;
    private final ModerationService moderation;
    private final JdbcTemplate jdbc;
    private final LocalDate today;

    public DemoDataSeeder(UserRepository users, PasswordEncoder passwordEncoder, ReportService reports,
            ClaimService claims, ConversationService conversations, ModerationService moderation, JdbcTemplate jdbc,
            Clock clock, FindBackProperties properties) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.reports = reports;
        this.claims = claims;
        this.conversations = conversations;
        this.moderation = moderation;
        this.jdbc = jdbc;
        ZoneId zone = properties.zoneId();
        this.today = LocalDate.now(clock.withZone(zone));
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            log.info("Demo seed skipped: database already has users");
            return;
        }
        seed();
        log.info("Demo data seeded. Sign in with any *@findback.demo account, password '{}'", DEMO_PASSWORD);
    }

    void seed() {
        String hash = passwordEncoder.encode(DEMO_PASSWORD);
        UserPrincipal asha = user("asha", "Asha Menon", hash, Role.USER);
        UserPrincipal ravi = user("ravi", "Ravi Kumar", hash, Role.USER);
        UserPrincipal meera = user("meera", "Meera Pillai", hash, Role.USER);
        UserPrincipal arjun = user("arjun", "Arjun Nair", hash, Role.USER);
        UserPrincipal neha = user("neha", "Neha Joseph", hash, Role.USER);
        UserPrincipal karthik = user("karthik", "Karthik Iyer", hash, Role.USER);
        UserPrincipal fatima = user("fatima", "Fatima Sheikh", hash, Role.USER);
        UserPrincipal vikram = user("vikram", "Vikram Rao", hash, Role.USER);
        user("admin", "Campus Moderator", hash, Role.ADMIN);

        // Background reports that make browsing realistic.
        lost(asha, "Data Structures textbook", Category.BOOKS, null, null,
                "Cormen's Introduction to Algorithms with pencil notes and a yellow bookmark.", "LIBRARY", 10, 16, 0);
        lost(ravi, "Dell laptop charger", Category.ELECTRONICS, "Dell", ItemColor.BLACK,
                "65W Dell charger with a long cable and a small tape mark near the plug.", "ACADEMIC_B", 8, 11, 30);
        lost(neha, "Grey hoodie", Category.CLOTHING, null, ItemColor.GREY,
                "Grey hoodie with the college fest logo on the back, size M.", "AUDITORIUM", 7, 19, 0);
        lost(vikram, "Casio scientific calculator", Category.ELECTRONICS, "Casio", ItemColor.GREY,
                "Casio fx-991ES calculator with a name sticker on the back cover.", "ACADEMIC_A", 6, 10, 0);
        found(vikram, "Black wristwatch", Category.ACCESSORIES, null, ItemColor.BLACK,
                "Analog watch with a leather strap, left in the gym changing room.", "SPORTS_COMPLEX", 6, 18, 30,
                "What is engraved on the back of the watch?", "Engraving reads 'Happy 18th'.");
        found(karthik, "Red umbrella", Category.OTHER, null, ItemColor.RED,
                "Foldable red umbrella with a wooden handle, handed in at the security desk.", "MAIN_GATE", 5, 9, 0,
                "What is written on the umbrella's strap?", "Strap has the initials S.P. in marker.");
        found(fatima, "Spectacles in a brown case", Category.ACCESSORIES, null, ItemColor.BLACK,
                "Black-frame glasses in a brown hard case at the library entrance.", "LIBRARY", 5, 13, 0,
                "What is written inside the case?", "An optician's address label inside the lid.");
        lost(arjun, "Steel water bottle", Category.OTHER, "Milton", ItemColor.SILVER,
                "Silver steel bottle covered in planet and rocket stickers.", "SPORTS_COMPLEX", 2, 17, 30);

        // Scenario 1: a lost wallet and a matching found wallet (ready for a claim).
        found(ravi, "Black leather wallet", Category.WALLETS, null, ItemColor.BLACK,
                "Found on a reading table on the first floor. Bi-fold, slightly torn corner, a few cards inside.",
                "LIBRARY", 2, 15, 10, "What is printed on the card in the front slot?",
                "Front slot: a metro card with a cat sticker.");
        lost(asha, "Black leather wallet", Category.WALLETS, "Woodland", ItemColor.BLACK,
                "Bi-fold wallet with a torn corner. Has my college ID and a metro card with a cat sticker.",
                "LIBRARY", 2, 14, 30);

        // Scenario 2: two similar backpacks, only one is the right one.
        found(arjun, "Blue Wildcraft backpack", Category.BAGS, "Wildcraft", ItemColor.BLUE,
                "Left on a canteen chair after lunch. Has a laptop sleeve and a red keychain.", "CANTEEN", 3, 13, 0,
                "What is inside the front pocket?", "Front pocket: a physics lab record and a red bottle-opener keychain.");
        found(fatima, "Navy blue backpack", Category.BAGS, "Skybags", ItemColor.BLUE,
                "Navy backpack near the library lockers, water bottle in the side pocket.", "LIBRARY", 3, 17, 30,
                "What is written inside the bag's top flap?", "Name label inside the flap: 'R. S.'");
        lost(meera, "Blue Wildcraft backpack", Category.BAGS, "Wildcraft", ItemColor.BLUE,
                "Blue backpack with a laptop sleeve, my physics record book and a red keychain.", "CANTEEN", 3, 12, 30);

        // Scenario 3: lost earphones with several candidates, one wrong claim and one genuine claim.
        Long earbuds = found(neha, "White earbuds case", Category.ELECTRONICS, null, ItemColor.WHITE,
                "White wireless earbuds case under a desk in Lab 3. Small scratch on the lid.", "LAB_COMPLEX", 4, 11, 0,
                "What is engraved or written on the case?", "Initials 'KI' scratched near the hinge.");
        found(arjun, "White earbuds", Category.ELECTRONICS, "Realme", ItemColor.WHITE,
                "Realme earbuds found between the auditorium seats in row F.", "AUDITORIUM", 4, 16, 0,
                "What colour are the ear tips?", "Ear tips are grey.");
        found(ravi, "AirPods case", Category.ELECTRONICS, "Apple", ItemColor.WHITE,
                "Empty Apple AirPods case left on the canteen counter.", "CANTEEN", 3, 10, 0,
                "What does the back of the case look like?", "A blue smiley sticker on the back.");
        Long karthikLost = lost(karthik, "White AirPods Pro", Category.ELECTRONICS, "Apple", ItemColor.WHITE,
                "Apple AirPods Pro in a white case, scratch on the lid, my initials near the hinge.", "LAB_COMPLEX", 4, 10, 15);
        Long wrongClaim = claims.submit(earbuds, new SubmitClaim("Nothing is written, they are plain.",
                "I lost white earbuds somewhere in the lab block.", null), vikram).id();
        claims.reject(wrongClaim, "The case has a clear engraving that your answer does not mention.", neha);
        claims.submit(earbuds, new SubmitClaim("My initials, KI, scratched near the hinge.",
                "Bought them in June; I can show the pairing on my phone at handover.", karthikLost), karthik);

        // Scenario 4: keys returned after a verified claim and a confirmed handover.
        Long keys = found(meera, "Keys with football keychain", Category.KEYS, null, ItemColor.SILVER,
                "Two keys on a ring with a small football keychain, found on the bench by the ground.",
                "FOOTBALL_GROUND", 9, 18, 0, "What is on the keychain?", "A small rubber football, slightly torn.");
        Long fatimaLost = lost(fatima, "Hostel room keys", Category.KEYS, null, ItemColor.SILVER,
                "Two keys on a ring with a mini football keychain.", "FOOTBALL_GROUND", 9, 17, 0);
        Long keysClaim = claims.submit(keys, new SubmitClaim("A small rubber football, a bit torn on one side.",
                null, fatimaLost), fatima).id();
        claims.approve(keysClaim, "Matches the keychain exactly.", meera);
        conversations.send(keysClaim, "I can hand them over at the Main Gate security desk at 5 pm.", meera);
        conversations.send(keysClaim, "Perfect, see you there. Thank you!", fatima);
        claims.confirmHandover(keysClaim, meera);
        claims.confirmHandover(keysClaim, fatima);

        // Scenario 5: an approved claim waiting for the second handover confirmation.
        Long idCard = found(asha, "Student ID card", Category.ID_CARDS, null, ItemColor.GREEN,
                "Student ID in a clear holder with a green lanyard, found on the stairs.", "ACADEMIC_B", 1, 9, 30,
                "Which department and year are printed on the card?", "CSE, second year.");
        Long raviLost = lost(ravi, "College ID card", Category.ID_CARDS, null, ItemColor.GREEN,
                "My ID card in a transparent holder with a green lanyard.", "ACADEMIC_A", 1, 8, 45);
        Long idClaim = claims.submit(idCard, new SubmitClaim("Computer Science and Engineering, second year.",
                null, raviLost), ravi).id();
        claims.approve(idClaim, null, asha);
        conversations.send(idClaim, "Approved! Can we meet at the Central Library front desk tomorrow at 11?", asha);
        conversations.send(idClaim, "Yes, that works. Thanks a lot!", ravi);
        claims.confirmHandover(idClaim, asha);

        // Scenario 6: a suspicious listing flagged by the community for moderators.
        Long spam = found(vikram, "Phones available cheap", Category.ELECTRONICS, null, null,
                "Found many phones, selling them at low prices. Message me for details.", "OTHER", 5, 20, 0,
                "Which phone do you want?", null);
        moderation.flag(spam, FlagReason.SPAM, "This is an advert, not a found item.", asha);
        moderation.flag(spam, FlagReason.SUSPICIOUS, "Selling 'found' phones is not allowed.", meera);

        // Reports were created just now; back-date their creation to shortly after the reported time.
        jdbc.update("""
                UPDATE reports SET created_at = occurred_at + interval '2 hours',
                                   updated_at = greatest(updated_at, occurred_at + interval '2 hours')
                 WHERE created_at > occurred_at + interval '2 hours'""");
        // The key recovery happened "a day after it was handed in", not at seed time.
        backdateRecovery(keysClaim, Duration.ofHours(26), keys, fatimaLost);
    }

    /**
     * Shifts a completed claim's timeline (claim, messages, resolved reports and their notifications) so it
     * completes {@code afterFound} after the found report was created. The audit log is left untouched: it
     * records when rows were really written, which is the honest answer for seeded data.
     */
    private void backdateRecovery(Long claimId, Duration afterFound, Long foundId, Long lostId) {
        Long shiftSeconds = jdbc.queryForObject("""
                SELECT extract(epoch FROM (r.created_at + make_interval(secs => ?)) - c.completed_at)::bigint
                  FROM claims c JOIN reports r ON r.id = c.report_id WHERE c.id = ?""",
                Long.class, afterFound.toSeconds(), claimId);
        if (shiftSeconds == null || shiftSeconds >= 0) {
            return;
        }
        jdbc.update("""
                UPDATE claims SET created_at = created_at + make_interval(secs => ?),
                                  updated_at = updated_at + make_interval(secs => ?),
                                  decided_at = decided_at + make_interval(secs => ?),
                                  finder_confirmed_at = finder_confirmed_at + make_interval(secs => ?),
                                  claimant_confirmed_at = claimant_confirmed_at + make_interval(secs => ?),
                                  completed_at = completed_at + make_interval(secs => ?)
                 WHERE id = ?""", shiftSeconds, shiftSeconds, shiftSeconds, shiftSeconds, shiftSeconds, shiftSeconds,
                claimId);
        jdbc.update("UPDATE claim_messages SET created_at = created_at + make_interval(secs => ?) WHERE claim_id = ?",
                shiftSeconds, claimId);
        jdbc.update("""
                UPDATE reports SET resolved_at = resolved_at + make_interval(secs => ?),
                                   updated_at = greatest(created_at, updated_at + make_interval(secs => ?))
                 WHERE id IN (?, ?)""", shiftSeconds, shiftSeconds, foundId, lostId);
        jdbc.update("""
                UPDATE notifications SET created_at = created_at + make_interval(secs => ?)
                 WHERE link IN (?, ?, ?)""", shiftSeconds, "/claims/" + claimId, "/items/" + foundId, "/items/" + lostId);
    }

    private UserPrincipal user(String handle, String name, String hash, Role role) {
        User user = users.save(new User(handle + "@findback.demo", hash, name, role));
        return UserPrincipal.from(user);
    }

    private Long lost(UserPrincipal owner, String title, Category category, String brand, ItemColor color,
            String description, String location, int daysAgo, int hour, int minute) {
        return reports.create(ReportType.LOST, new ReportForm(title, category, brand, color, description, location,
                null, today.minusDays(daysAgo), LocalTime.of(hour, minute), null, null), owner).id();
    }

    private Long found(UserPrincipal owner, String title, Category category, String brand, ItemColor color,
            String description, String location, int daysAgo, int hour, int minute, String question,
            String privateNotes) {
        return reports.create(ReportType.FOUND, new ReportForm(title, category, brand, color, description, location,
                null, today.minusDays(daysAgo), LocalTime.of(hour, minute), question, privateNotes), owner).id();
    }
}
