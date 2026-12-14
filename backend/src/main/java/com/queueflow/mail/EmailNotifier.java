package com.queueflow.mail;

import com.queueflow.config.AppProperties;
import com.queueflow.domain.*;
import com.queueflow.dto.AnalyticsDtos.Report;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.queueflow.mail.EmailTemplates.*;

/**
 * Composes QueueFlow's emails. Journey emails respect the user's email
 * preference; account and security emails
 * are always sent. Walk-in visitors without a real address are never emailed.
 */
@Component
public class EmailNotifier {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm");

    private final EmailService email;
    private final String appUrl;

    public EmailNotifier(EmailService email, AppProperties props) {
        this.email = email;
        this.appUrl = props.mail().appUrl().replaceAll("/+$", "");
    }

    // ------------------------------------------------------------------ account &
    // security (always sent)

    public void welcomeCustomer(User u) {
        String body = p("Hi " + esc(firstName(u)) + ",")
                + p("Welcome to QueueFlow. Your account is ready. You can now request services, get your token "
                        + "before you arrive, and follow your whole visit across departments live.")
                + button("Open QueueFlow", appUrl + "/my/new")
                + p("Tip: keep the QueueFlow page open on your phone. It tells you where to go next and alerts you when it's your turn.");
        send(u, "ACCOUNT", "Welcome to QueueFlow", "Your account is ready", body, false);
    }

    public void accountCreatedByAdmin(User u) {
        String role = switch (u.getRole()) {
            case ADMIN -> "Administrator";
            case STAFF -> "Staff" + (u.getDepartment() != null ? " - " + u.getDepartment().getName() : "");
            case CUSTOMER -> "Customer";
        };
        String body = p("Hi " + esc(firstName(u)) + ",")
                + p("An administrator has created a QueueFlow account for you.")
                + details(List.of(new String[] { "Sign-in email", u.getEmail() }, new String[] { "Role", role }))
                + p("Your initial password will be given to you by your administrator. Please change it after your first sign-in (Profile -> Change password).")
                + button("Sign in", appUrl + "/login");
        send(u, "ACCOUNT", "Your QueueFlow account", "Your QueueFlow account has been created", body, false);
    }

    public void passwordResetByAdmin(User u) {
        String body = p("Hi " + esc(firstName(u)) + ",")
                + p("An administrator has reset the password of your QueueFlow account. Ask your administrator for the new password and change it after signing in.")
                + callout("If you did not expect this, contact your administrator immediately.", "#d4380d")
                + button("Sign in", appUrl + "/login");
        send(u, "SECURITY", "Your QueueFlow password was reset", "Your password was reset", body, false);
    }

    public void passwordChanged(User u) {
        String body = p("Hi " + esc(firstName(u)) + ",")
                + p("The password of your QueueFlow account was changed on "
                        + esc(LocalDateTime.now().format(DATE_TIME)) + ".")
                + callout(
                        "If this wasn't you, reset your password right away using <b>Forgot password</b> on the sign-in page.",
                        "#d4380d")
                + button("Go to sign in", appUrl + "/login");
        send(u, "SECURITY", "Your QueueFlow password was changed", "Password changed", body, false);
    }

    public void passwordResetLink(User u, String rawToken, int validMinutes) {
        String link = appUrl + "/reset-password?token=" + rawToken;
        String body = p("Hi " + esc(firstName(u)) + ",")
                + p("We received a request to reset the password of your QueueFlow account. Click the button below to choose a new password.")
                + button("Reset my password", link)
                + p("This link works once and expires in " + validMinutes + " minutes.")
                + callout("If you didn't ask for this, you can ignore this email. Your password stays the same.",
                        "#8c8c8c")
                + p("<span style=\"font-size:12px;color:#6b7280;\">Button not working? Copy this link into your browser:<br>"
                        + esc(link) + "</span>");
        send(u, "SECURITY", "Reset your QueueFlow password", "Reset your password", body, false);
    }

    // ------------------------------------------------------------------ journey
    // (respects preference)

    public void journeyRegistered(Journey j) {
        User c = j.getCustomer();
        List<JourneyStage> waiting = j.getStages().stream().filter(s -> s.getStatus() == StageStatus.WAITING).toList();
        StringBuilder body = new StringBuilder(p("Hi " + esc(firstName(c)) + ","))
                .append(p("Your request <b>" + esc(j.getReferenceNo()) + "</b> for <b>" + esc(j.getWorkflowName())
                        + "</b> is registered."));
        for (JourneyStage s : waiting) {
            body.append(token(s.getTokenNumber(), "Your token for " + s.getService().getName()));
            body.append(details(List.of(
                    new String[] { "Go to", s.getDepartment().getName() + location(s.getDepartment()) },
                    new String[] { "Expected counter",
                            s.getCounter() != null ? s.getCounter().getName() : "First available" })));
        }
        body.append(p("<b>Your visit plan</b>")).append(stepTable(j, false))
                .append(p("We'll tell you each time a new step opens and when it's your turn."))
                .append(button("Track my visit live", appUrl + "/my"));
        send(c, "JOURNEY", "Request " + j.getReferenceNo() + " registered - token "
                + (waiting.isEmpty() ? "" : waiting.get(0).getTokenNumber()),
                "Your request is registered", body.toString(), true);
    }

    public void called(JourneyStage s) {
        User c = s.getJourney().getCustomer();
        Department d = s.getDepartment();
        String body = p("Hi " + esc(firstName(c)) + ", it's your turn now.")
                + token(s.getTokenNumber(), "Now serving")
                + details(List.of(
                        new String[] { "Please go to",
                                s.getCounter() != null ? s.getCounter().getName() : "the counter" },
                        new String[] { "Department", d.getName() + location(d) },
                        new String[] { "Service", s.getService().getName() }))
                + callout(
                        "If you don't arrive in a few minutes, your token may be marked as missed. You can rejoin the queue from your dashboard.",
                        "#fa8c16")
                + button("Open my visit", appUrl + "/my");
        send(c, "JOURNEY", "It's your turn: " + s.getTokenNumber() + " - "
                + (s.getCounter() != null ? s.getCounter().getName() : d.getName()), "It's your turn", body, true);
    }

    public void missed(JourneyStage s) {
        User c = s.getJourney().getCustomer();
        String body = p("Hi " + esc(firstName(c)) + ",")
                + p("You were called for token <b>" + esc(s.getTokenNumber()) + "</b> at <b>"
                        + esc(s.getDepartment().getName())
                        + "</b> but did not arrive, so the token was marked as missed.")
                + p("No problem. Use <b>Rejoin queue</b> on your dashboard or ask at the front desk to get back in line.")
                + button("Rejoin the queue", appUrl + "/my");
        send(c, "JOURNEY", "Missed call for token " + s.getTokenNumber(), "You missed your call", body, true);
    }

    public void journeyCompleted(Journey j) {
        User c = j.getCustomer();
        long minutes = j.getCompletedAt() != null ? Duration.between(j.getCreatedAt(), j.getCompletedAt()).toMinutes()
                : 0;
        String body = p("Hi " + esc(firstName(c)) + ",")
                + p("Your visit <b>" + esc(j.getReferenceNo()) + "</b> (" + esc(j.getWorkflowName())
                        + ") is complete. Thank you for visiting.")
                + details(List.of(
                        new String[] { "Started", j.getCreatedAt().format(DATE_TIME) },
                        new String[] { "Completed",
                                j.getCompletedAt() != null ? j.getCompletedAt().format(DATE_TIME) : "-" },
                        new String[] { "Total time", minutes + " min" }))
                + p("<b>Summary</b>") + stepTable(j, true)
                + button("View my history", appUrl + "/my/history");
        send(c, "JOURNEY", "Visit complete - " + j.getReferenceNo(), "Your visit is complete", body, true);
    }

    public void journeyClosed(Journey j, JourneyStatus status, String reason) {
        User c = j.getCustomer();
        boolean expired = status == JourneyStatus.EXPIRED;
        String body = p("Hi " + esc(firstName(c)) + ",")
                + p("Your request <b>" + esc(j.getReferenceNo()) + "</b> (" + esc(j.getWorkflowName()) + ") was "
                        + (expired ? "closed because it was not completed by the end of the day." : "cancelled.")
                        + (reason != null && !expired ? " Reason: " + esc(reason) + "." : ""))
                + p("All tokens for this request are no longer valid. If you still need the service, start a new request.")
                + button("Start a new request", appUrl + "/my/new");
        send(c, "JOURNEY", "Request " + j.getReferenceNo() + (expired ? " expired" : " cancelled"),
                expired ? "Your request expired" : "Your request was cancelled", body, true);
    }

    // ------------------------------------------------------------------ admin

    public void dailyReport(User admin, Report r) {
        var s = r.summary();
        List<List<String>> depts = r.departments().stream()
                .map(d -> List.of(d.name(), String.valueOf(d.served()), d.avgWaitMinutes() + " min",
                        d.maxWaitMinutes() + " min", d.slaBreachRate() + "%", String.valueOf(d.noShows())))
                .toList();
        String body = p("Hi " + esc(firstName(admin)) + ", here is today's operations summary ("
                + esc(r.from().toString()) + ").")
                + details(List.of(
                        new String[] { "Journeys",
                                s.totalJourneys() + " (" + s.walkIns() + " walk-in, " + s.online() + " online)" },
                        new String[] { "Completed", s.completedJourneys() + " (" + s.completionRate() + "%)" },
                        new String[] { "Still active / cancelled / expired",
                                s.activeJourneys() + " / " + s.cancelledJourneys() + " / " + s.expiredJourneys() },
                        new String[] { "Services delivered", String.valueOf(s.stagesServed()) },
                        new String[] { "Average wait", s.avgWaitMinutes() + " min" },
                        new String[] { "Average service", s.avgServiceMinutes() + " min" },
                        new String[] { "Waits over SLA", s.slaBreachRate() + "%" },
                        new String[] { "No-shows", String.valueOf(s.noShows()) }))
                + (depts.isEmpty() ? p("No department activity today.")
                        : p("<b>By department</b>") + table(
                                List.of("Department", "Served", "Avg wait", "Max wait", "Over SLA", "No-shows"), depts))
                + button("Open analytics", appUrl + "/admin/reports");
        send(admin, "REPORT", "QueueFlow daily report - " + r.from(), "Daily operations report", body, true);
    }

    public void test(String to) {
        String body = p("This is a test email from QueueFlow.")
                + p("If you can read this, email delivery is configured correctly.")
                + details(List.<String[]>of(new String[] { "Sent at", LocalDateTime.now().format(DATE_TIME) }));
        email.queue(to, null, null, "TEST", "QueueFlow test email",
                layout("Email delivery works", "Test email", body, footer(appUrl, false)));
    }

    // ------------------------------------------------------------------ helpers

    private void send(User u, String category, String subject, String heading, String body, boolean preferenceManaged) {
        if (!u.hasDeliverableEmail() || (preferenceManaged && !u.isEmailNotifications())) {
            return;
        }
        email.queue(u.getEmail(), u.getFullName(), u.getId(), category, subject,
                layout(subject, heading, body, footer(appUrl, preferenceManaged)));
    }

    private String stepTable(Journey j, boolean withTimes) {
        List<List<String>> rows = new ArrayList<>();
        j.getStages().stream()
                .sorted(Comparator.comparingInt(JourneyStage::getStepOrder).thenComparing(JourneyStage::getId))
                .forEach(s -> {
                    List<String> row = new ArrayList<>(List.of(s.getService().getName(), s.getDepartment().getName(),
                            s.getTokenNumber() != null ? s.getTokenNumber() : "-", statusLabel(s.getStatus())));
                    if (withTimes) {
                        row.add(s.getCompletedAt() != null ? s.getCompletedAt().format(TIME) : "-");
                    }
                    rows.add(row);
                });
        List<String> headers = new ArrayList<>(List.of("Service", "Department", "Token", "Status"));
        if (withTimes) {
            headers.add("Done at");
        }
        return table(headers, rows);
    }

    private static String statusLabel(StageStatus s) {
        return switch (s) {
            case LOCKED -> "Upcoming";
            case WAITING -> "Waiting";
            case CALLED -> "Called";
            case IN_SERVICE -> "In service";
            case COMPLETED -> "Completed";
            case SKIPPED -> "Skipped";
            case NO_SHOW -> "Missed";
            case CANCELLED -> "Cancelled";
        };
    }

    private static String location(Department d) {
        return d.getLocation() != null ? " (" + d.getLocation() + ")" : "";
    }

    private static String firstName(User u) {
        String n = u.getFullName() == null ? "" : u.getFullName().trim();
        int sp = n.indexOf(' ');
        return sp > 0 ? n.substring(0, sp) : n;
    }
}
