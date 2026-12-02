package com.queueflow.mail;

import com.queueflow.domain.Role;
import com.queueflow.domain.User;
import com.queueflow.dto.AnalyticsDtos.Report;
import com.queueflow.repository.UserRepository;
import com.queueflow.service.AnalyticsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/** Emails the day's operations summary to every active administrator. */
@Component
public class DailyReportJob {

    private static final Logger log = LoggerFactory.getLogger(DailyReportJob.class);

    private final UserRepository users;
    private final AnalyticsService analytics;
    private final EmailNotifier mail;

    public DailyReportJob(UserRepository users, AnalyticsService analytics, EmailNotifier mail) {
        this.users = users;
        this.analytics = analytics;
        this.mail = mail;
    }

    @Scheduled(cron = "${queueflow.mail.daily-report-cron}")
    @Transactional
    public void sendScheduled() {
        int sent = send();
        log.info("Daily report queued for {} administrator(s)", sent);
    }

    /** Queues today's report for all active admins; returns how many were queued. */
    @Transactional
    public int send() {
        LocalDate today = LocalDate.now();
        Report report = analytics.report(today, today);
        List<User> admins = users.search(Role.ADMIN, true, null, Pageable.unpaged()).getContent();
        admins.forEach(a -> mail.dailyReport(a, report));
        return admins.size();
    }
}
