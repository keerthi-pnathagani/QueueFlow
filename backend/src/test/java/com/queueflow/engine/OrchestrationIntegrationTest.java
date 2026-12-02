package com.queueflow.engine;

import com.queueflow.common.exception.ApiException;
import com.queueflow.domain.*;
import com.queueflow.dto.JourneyDtos.JourneyResponse;
import com.queueflow.dto.JourneyDtos.StageResponse;
import com.queueflow.dto.JourneyDtos.WalkInJourneyRequest;
import com.queueflow.dto.MasterDataDtos.CounterResponse;
import com.queueflow.dto.QueueDtos.CounterConsole;
import com.queueflow.dto.QueueDtos.QueueTicket;
import com.queueflow.dto.AuthDtos;
import com.queueflow.repository.EmailMessageRepository;
import com.queueflow.repository.UserRepository;
import com.queueflow.service.AuthService;
import com.queueflow.repository.WorkflowRepository;
import com.queueflow.service.CounterAdminService;
import com.queueflow.service.JourneyService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Drives the real engine (H2, seeded demo data) through the main orchestration scenarios. */
@SpringBootTest(properties = {
        // a fresh in-memory database per Spring context, so tests never see each other's data
        "spring.datasource.url=jdbc:h2:mem:qf-${random.uuid};MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE,USER",
        // emails are recorded in the outbox (status SKIPPED) but never sent from tests
        "queueflow.mail.enabled=false"
})
@ActiveProfiles("h2")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class OrchestrationIntegrationTest {

    @Autowired JourneyService journeys;
    @Autowired QueueOperationsService ops;
    @Autowired CounterAdminService counterAdmin;
    @Autowired UserRepository users;
    @Autowired WorkflowRepository workflows;
    @Autowired EmailMessageRepository emails;
    @Autowired AuthService auth;

    private List<com.queueflow.domain.EmailMessage> emailsTo(String recipient) {
        return emails.findAll().stream().filter(m -> m.getRecipient().equals(recipient)).toList();
    }

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    // ------------------------------------------------------------------ helpers

    private User user(String email) {
        return users.findByEmailIgnoreCase(email).orElseThrow();
    }

    private void as(String email) {
        User u = user(email);
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").subject(String.valueOf(u.getId()))
                .claim("name", u.getFullName()).claim("roles", List.of(u.getRole().name())).build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + u.getRole()))));
    }

    private Long workflowId(String code) {
        return workflows.findAll().stream().filter(w -> w.getCode().equals(code)).findFirst().orElseThrow().getId();
    }

    private Long counterId(String deptCode, String code) {
        return counterAdmin.list(null).stream()
                .filter(c -> c.departmentCode().equals(deptCode) && c.code().equals(code))
                .map(CounterResponse::id).findFirst().orElseThrow();
    }

    /** Staff registers a brand-new walk-in visitor. */
    private JourneyResponse walkIn(String workflow, Priority priority) {
        as("anita.sharma@queueflow.local");
        return journeys.startWalkIn(new WalkInJourneyRequest(workflowId(workflow), null,
                new com.queueflow.dto.JourneyDtos.NewCustomer("Visitor " + UUID.randomUUID().toString().substring(0, 6), null, null),
                priority, null));
    }

    /** Opens the counter as the staff member, calls the next ticket, serves it and returns the served ticket. */
    private QueueTicket serveNext(String staffEmail, String dept, String counter) {
        as(staffEmail);
        Long id = counterId(dept, counter);
        if (counterAdmin.get(id).status() == CounterStatus.CLOSED) {
            ops.openCounter(id);
        }
        CounterConsole con = ops.callNext(id);
        QueueTicket t = con.current();
        ops.start(t.stageId());
        ops.complete(t.stageId(), "done");
        return t;
    }

    private StageResponse stage(JourneyResponse j, String serviceName) {
        return j.stages().stream().filter(s -> s.serviceName().equals(serviceName)).findFirst().orElseThrow();
    }

    private JourneyResponse reload(JourneyResponse j) {
        as("admin@queueflow.local");
        return journeys.get(j.id());
    }

    // ------------------------------------------------------------------ scenarios

    @Test
    void dependenciesActivateParallelStagesAndCompleteTheJourney() {
        JourneyResponse j = walkIn("DIAGNOSTIC", Priority.NORMAL);
        assertThat(stage(j, "Returning Patient Check-in").status()).isEqualTo(StageStatus.WAITING);
        assertThat(stage(j, "Returning Patient Check-in").tokenNumber()).startsWith("REG-");
        assertThat(stage(j, "General Physician Consultation").status()).isEqualTo(StageStatus.LOCKED);

        serveNext("anita.sharma@queueflow.local", "REG", "C1");
        serveNext("meera.iyer@queueflow.local", "OPD", "R101");

        j = reload(j);
        assertThat(stage(j, "Blood Sample Collection").status()).isEqualTo(StageStatus.WAITING);
        assertThat(stage(j, "X-Ray Imaging").status()).isEqualTo(StageStatus.WAITING);
        assertThat(stage(j, "Bill Payment").status()).isEqualTo(StageStatus.LOCKED);

        serveNext("suresh.kumar@queueflow.local", "LAB", "S1");
        j = reload(j);
        assertThat(stage(j, "Bill Payment").status()).as("billing waits for both lab and x-ray").isEqualTo(StageStatus.LOCKED);

        serveNext("vikram.singh@queueflow.local", "RAD", "XR1");
        serveNext("rohan.mehta@queueflow.local", "BIL", "W1");
        serveNext("farhan.ali@queueflow.local", "PHR", "P1");

        j = reload(j);
        assertThat(j.status()).isEqualTo(JourneyStatus.COMPLETED);
        assertThat(j.progressPercent()).isEqualTo(100);
    }

    @Test
    void emergencyIsCalledBeforeEarlierNormalTickets() {
        JourneyResponse normal = walkIn("REFILL", Priority.NORMAL);
        JourneyResponse emergency = walkIn("REFILL", Priority.EMERGENCY);

        QueueTicket first = serveNext("anita.sharma@queueflow.local", "REG", "C1");
        assertThat(first.journeyId()).isEqualTo(emergency.id());
        QueueTicket second = serveNext("anita.sharma@queueflow.local", "REG", "C1");
        assertThat(second.journeyId()).isEqualTo(normal.id());
    }

    @Test
    void ticketsAreBalancedAcrossOpenCountersAndRebalancedWhenOneCloses() {
        Long c1 = counterId("REG", "C1");
        Long c2 = counterId("REG", "C2");
        as("anita.sharma@queueflow.local");
        ops.openCounter(c1);
        as("rahul.verma@queueflow.local");
        ops.openCounter(c2);

        for (int i = 0; i < 4; i++) {
            walkIn("REFILL", Priority.NORMAL);
        }
        as("anita.sharma@queueflow.local");
        CounterConsole con = ops.console(c1);
        assertThat(con.departmentQueue()).hasSize(4);
        assertThat(con.departmentQueue().stream().filter(t -> c1.equals(t.counterId())).count()).isEqualTo(2);
        assertThat(con.departmentQueue().stream().filter(t -> c2.equals(t.counterId())).count()).isEqualTo(2);

        as("rahul.verma@queueflow.local");
        ops.closeCounter(c2);
        as("anita.sharma@queueflow.local");
        assertThat(ops.console(c1).assignedQueue()).as("all tickets move to the remaining open counter").hasSize(4);
    }

    @Test
    void customerBusyAtAnotherCounterIsSkippedButKeepsTheirPlace() {
        JourneyResponse j = walkIn("DIAGNOSTIC", Priority.NORMAL);
        serveNext("anita.sharma@queueflow.local", "REG", "C1");
        serveNext("meera.iyer@queueflow.local", "OPD", "R101");

        // customer is now waiting at both LAB and RAD; radiology calls them first
        as("vikram.singh@queueflow.local");
        Long xray = counterId("RAD", "XR1");
        ops.openCounter(xray);
        ops.callNext(xray);

        as("suresh.kumar@queueflow.local");
        Long lab = counterId("LAB", "S1");
        ops.openCounter(lab);
        assertThatThrownBy(() -> ops.callNext(lab))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo("QUEUE_EMPTY"));

        j = reload(j);
        assertThat(stage(j, "Blood Sample Collection").status()).isEqualTo(StageStatus.WAITING);
        assertThat(stage(j, "Blood Sample Collection").queuePosition()).isEqualTo(1);
    }

    @Test
    void duplicateActiveRequestForSameWorkflowIsRejected() {
        as("customer@queueflow.local");
        journeys.startOwn(new com.queueflow.dto.JourneyDtos.CreateJourneyRequest(workflowId("REFILL"), null));
        assertThatThrownBy(() -> journeys.startOwn(new com.queueflow.dto.JourneyDtos.CreateJourneyRequest(workflowId("REFILL"), null)))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo("DUPLICATE_JOURNEY"));
    }

    @Test
    void customerJourneyProducesRegistrationCalledAndCompletionEmails() {
        as("customer@queueflow.local");
        journeys.startOwn(new com.queueflow.dto.JourneyDtos.CreateJourneyRequest(workflowId("INSURANCE"), null));
        serveNext("rohan.mehta@queueflow.local", "BIL", "W2");

        List<String> subjects = emailsTo("customer@queueflow.local").stream()
                .map(com.queueflow.domain.EmailMessage::getSubject).toList();
        assertThat(subjects).anyMatch(x -> x.contains("registered"));
        assertThat(subjects).anyMatch(x -> x.startsWith("It's your turn: BIL-"));
        assertThat(subjects).anyMatch(x -> x.startsWith("Visit complete"));
        assertThat(emailsTo("customer@queueflow.local"))
                .allMatch(m -> m.getStatus() == com.queueflow.domain.EmailMessage.Status.SKIPPED);
    }

    @Test
    void walkInVisitorWithoutEmailIsNeverMailed() {
        walkIn("REFILL", Priority.NORMAL);
        assertThat(emails.findAll()).noneMatch(m -> m.getRecipient().endsWith("@walkin.queueflow.local"));
    }

    @Test
    void forgotPasswordEmailsAOneTimeLinkThatResetsThePassword() {
        auth.forgotPassword(new AuthDtos.ForgotPasswordRequest("customer@queueflow.local"));
        var mail = emailsTo("customer@queueflow.local").stream()
                .filter(m -> m.getSubject().contains("Reset")).findFirst().orElseThrow();
        Matcher m = Pattern.compile("reset-password\\?token=([A-Za-z0-9_-]+)").matcher(mail.getBodyHtml());
        assertThat(m.find()).isTrue();
        String token = m.group(1);

        auth.resetPassword(new AuthDtos.ResetPasswordRequest(token, "NewSecret@456"));
        assertThat(auth.login(new AuthDtos.LoginRequest("customer@queueflow.local", "NewSecret@456")).accessToken()).isNotBlank();

        // the link works only once
        assertThatThrownBy(() -> auth.resetPassword(new AuthDtos.ResetPasswordRequest(token, "Another@789")))
                .isInstanceOf(ApiException.class);
        // unknown emails behave identically (no account enumeration) and send nothing
        auth.forgotPassword(new AuthDtos.ForgotPasswordRequest("nobody@example.com"));
        assertThat(emailsTo("nobody@example.com")).isEmpty();
    }
}
