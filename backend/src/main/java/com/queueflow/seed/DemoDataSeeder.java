package com.queueflow.seed;

import com.queueflow.config.AppProperties;
import com.queueflow.domain.*;
import com.queueflow.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

/**
 * Loads a realistic hospital setup (departments, services, counters, staff,
 * workflows, customers) plus a week of
 * historical journeys so dashboards have data on first start. Runs only when
 * the database has no users.
 */
@Component
@Order(1)
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final int HISTORY_DAYS = 7;

    private final AppProperties props;
    private final UserRepository users;
    private final DepartmentRepository departments;
    private final ServiceOfferingRepository services;
    private final ServiceCounterRepository counters;
    private final WorkflowRepository workflows;
    private final JourneyRepository journeys;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;

    private final Map<String, Department> dept = new LinkedHashMap<>();
    private final Map<String, ServiceOffering> svc = new LinkedHashMap<>();
    private final Map<String, List<ServiceCounter>> countersByDept = new HashMap<>();
    private final Map<String, List<User>> staffByDept = new HashMap<>();
    private final List<User> customers = new ArrayList<>();
    private final Random random = new Random(42);
    private int historySeq;

    public DemoDataSeeder(AppProperties props, UserRepository users, DepartmentRepository departments,
            ServiceOfferingRepository services, ServiceCounterRepository counters,
            WorkflowRepository workflows, JourneyRepository journeys, PasswordEncoder encoder,
            PlatformTransactionManager txManager) {
        this.props = props;
        this.users = users;
        this.departments = departments;
        this.services = services;
        this.counters = counters;
        this.workflows = workflows;
        this.journeys = journeys;
        this.encoder = encoder;
        this.tx = new TransactionTemplate(txManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!props.seed().enabled() || users.count() > 0) {
            return;
        }
        log.info("Empty database detected - loading QueueFlow demo data...");
        tx.executeWithoutResult(s -> seedMasterData());
        tx.executeWithoutResult(s -> seedHistory());
        log.info("Demo data loaded. Sign in as admin@queueflow.local / Admin@123 (see README for all accounts).");
    }

    // ------------------------------------------------------------------------------------------
    // master data

    private void seedMasterData() {
        department("REG", "Registration & Front Desk", "Patient registration, check-in and enquiries",
                "Ground Floor, Block A");
        department("OPD", "Outpatient Consultation", "General and specialist doctor consultations",
                "First Floor, Block A");
        department("LAB", "Laboratory", "Sample collection for pathology tests", "Ground Floor, Block B");
        department("RAD", "Radiology & Imaging", "X-Ray and ultrasound imaging", "Lower Ground, Block B");
        department("BIL", "Billing & Insurance", "Payments, invoices and insurance claims", "Ground Floor, Block A");
        department("PHR", "Pharmacy", "Prescription medicine dispensing", "Ground Floor, Block C");

        service("REG", "REG-NEW", "New Patient Registration", 6, 15);
        service("REG", "REG-RET", "Returning Patient Check-in", 3, 10);
        service("OPD", "OPD-GEN", "General Physician Consultation", 12, 30);
        service("OPD", "OPD-ORTHO", "Orthopedic Consultation", 15, 30);
        service("LAB", "LAB-BLOOD", "Blood Sample Collection", 5, 15);
        service("LAB", "LAB-URINE", "Urine Sample Collection", 3, 15);
        service("RAD", "RAD-XRAY", "X-Ray Imaging", 10, 20);
        service("RAD", "RAD-USG", "Ultrasound Scan", 20, 30);
        service("BIL", "BIL-PAY", "Bill Payment", 4, 10);
        service("BIL", "BIL-INS", "Insurance Claim Processing", 12, 20);
        service("PHR", "PHR-DISP", "Medicine Dispensing", 5, 10);

        counter("REG", "C1", "Registration Desk 1");
        counter("REG", "C2", "Registration Desk 2");
        counter("REG", "C3", "Registration Desk 3");
        counter("OPD", "R101", "Consultation Room 101", "OPD-GEN");
        counter("OPD", "R102", "Consultation Room 102", "OPD-GEN");
        counter("OPD", "R103", "Ortho Room 103", "OPD-ORTHO");
        counter("LAB", "S1", "Sample Booth 1");
        counter("LAB", "S2", "Sample Booth 2");
        counter("RAD", "XR1", "X-Ray Room 1", "RAD-XRAY");
        counter("RAD", "US1", "Ultrasound Room 1", "RAD-USG");
        counter("BIL", "W1", "Billing Window 1", "BIL-PAY");
        counter("BIL", "W2", "Billing Window 2");
        counter("PHR", "P1", "Pharmacy Counter 1");
        counter("PHR", "P2", "Pharmacy Counter 2");

        String adminHash = encoder.encode("Admin@123");
        String staffHash = encoder.encode("Staff@123");
        String customerHash = encoder.encode("Customer@123");

        user("System Administrator", "admin@queueflow.local", "+91 90000 00001", adminHash, Role.ADMIN, null);
        user("Operations Manager", "ops.manager@queueflow.local", "+91 90000 00002", adminHash, Role.ADMIN, null);
        staff("REG", staffHash, "Anita Sharma", "Rahul Verma");
        staff("OPD", staffHash, "Meera Iyer", "Arjun Rao", "Kavya Nair");
        staff("LAB", staffHash, "Suresh Kumar", "Priya Das");
        staff("RAD", staffHash, "Vikram Singh", "Neha Kapoor");
        staff("BIL", staffHash, "Rohan Mehta", "Divya Pillai");
        staff("PHR", staffHash, "Farhan Ali", "Sneha Reddy");

        customers.add(user("Demo Customer", "customer@queueflow.local", "+91 98000 00000", customerHash, Role.CUSTOMER,
                null));
        String[] names = { "Aarav Patel", "Ishita Gupta", "Kabir Khan", "Sara Thomas", "Vivaan Joshi", "Ananya Bose",
                "Reyansh Malhotra", "Diya Menon", "Aditya Kulkarni", "Myra Chatterjee", "Krishna Reddy",
                "Aisha Siddiqui",
                "Arnav Desai", "Kiara Fernandes", "Dhruv Bhat", "Saanvi Jain", "Ayaan Mishra", "Pari Saxena",
                "Rudra Pandey", "Anvi Kaur", "Shaurya Nanda", "Navya Hegde", "Vihaan Agarwal", "Tara Dutta" };
        for (int i = 0; i < names.length; i++) {
            String email = names[i].toLowerCase().replace(' ', '.') + "@example.com";
            customers.add(user(names[i], email, "+91 98%03d %05d".formatted(100 + i, 10000 + i * 37), customerHash,
                    Role.CUSTOMER, null));
        }

        workflow("OUTPATIENT", "Outpatient Consultation", "Consultations",
                "Register, see a general physician, pay and collect medicines.",
                step("a", "REG-NEW", 1), step("b", "OPD-GEN", 2, "a"), step("c", "BIL-PAY", 3, "b"),
                step("d", "PHR-DISP", 4, "c"));
        workflow("DIAGNOSTIC", "Full Diagnostic Check-up", "Diagnostics",
                "Consultation followed by blood test and X-ray in parallel, then billing and pharmacy.",
                step("a", "REG-RET", 1), step("b", "OPD-GEN", 2, "a"), step("c", "LAB-BLOOD", 3, "b"),
                step("d", "RAD-XRAY", 3, "b"), step("e", "BIL-PAY", 4, "c", "d"), step("f", "PHR-DISP", 5, "e"));
        workflow("ORTHO", "Orthopedic Visit with X-Ray", "Consultations",
                "X-ray first so the orthopedic specialist can review it during the consultation.",
                step("a", "REG-RET", 1), step("b", "RAD-XRAY", 2, "a"), step("c", "OPD-ORTHO", 3, "b"),
                step("d", "BIL-PAY", 4, "c"));
        workflow("LABTEST", "Lab Test Only", "Diagnostics",
                "Pay at billing, then give blood and urine samples.",
                step("a", "REG-RET", 1), step("b", "BIL-PAY", 2, "a"), step("c", "LAB-BLOOD", 3, "b"),
                step("d", "LAB-URINE", 3, "b"));
        workflow("PRENATAL", "Prenatal Ultrasound", "Diagnostics",
                "Ultrasound scan followed by a consultation and billing.",
                step("a", "REG-RET", 1), step("b", "RAD-USG", 2, "a"), step("c", "OPD-GEN", 3, "b"),
                step("d", "BIL-PAY", 4, "c"));
        workflow("REFILL", "Prescription Refill", "Pharmacy",
                "Quick check-in and collect repeat medicines.",
                step("a", "REG-RET", 1), step("b", "PHR-DISP", 2, "a"));
        workflow("INSURANCE", "Insurance Claim", "Billing",
                "Submit and process an insurance claim at the billing desk.",
                step("a", "BIL-INS", 1));
    }

    private void department(String code, String name, String description, String location) {
        Department d = new Department();
        d.setCode(code);
        d.setName(name);
        d.setDescription(description);
        d.setLocation(location);
        d.setOpenTime(LocalTime.of(8, 0));
        d.setCloseTime(LocalTime.of(20, 0));
        dept.put(code, departments.save(d));
    }

    private void service(String deptCode, String code, String name, int avg, int target) {
        ServiceOffering s = new ServiceOffering();
        s.setDepartment(dept.get(deptCode));
        s.setCode(code);
        s.setName(name);
        s.setAvgServiceMinutes(avg);
        s.setTargetWaitMinutes(target);
        svc.put(code, services.save(s));
    }

    private void counter(String deptCode, String code, String name, String... serviceCodes) {
        ServiceCounter c = new ServiceCounter();
        c.setDepartment(dept.get(deptCode));
        c.setCode(code);
        c.setName(name);
        c.setStatus(CounterStatus.CLOSED);
        Arrays.stream(serviceCodes).map(svc::get).forEach(c.getServices()::add);
        countersByDept.computeIfAbsent(deptCode, k -> new ArrayList<>()).add(counters.save(c));
    }

    private void staff(String deptCode, String hash, String... names) {
        for (String n : names) {
            String email = n.toLowerCase().replace(' ', '.') + "@queueflow.local";
            staffByDept.computeIfAbsent(deptCode, k -> new ArrayList<>())
                    .add(user(n, email, null, hash, Role.STAFF, dept.get(deptCode)));
        }
    }

    private User user(String name, String email, String phone, String hash, Role role, Department d) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPhone(phone);
        u.setPasswordHash(hash);
        u.setRole(role);
        u.setDepartment(d);
        return users.save(u);
    }

    private record StepDef(String key, String service, int order, String[] prerequisites) {
    }

    private static StepDef step(String key, String service, int order, String... prerequisites) {
        return new StepDef(key, service, order, prerequisites);
    }

    private void workflow(String code, String name, String category, String description, StepDef... steps) {
        Workflow w = new Workflow();
        w.setCode(code);
        w.setName(name);
        w.setCategory(category);
        w.setDescription(description);
        Map<String, WorkflowStep> byKey = new HashMap<>();
        for (StepDef sd : steps) {
            WorkflowStep ws = new WorkflowStep();
            ws.setWorkflow(w);
            ws.setService(svc.get(sd.service()));
            ws.setStepOrder(sd.order());
            w.getSteps().add(ws);
            byKey.put(sd.key(), ws);
        }
        for (StepDef sd : steps) {
            for (String p : sd.prerequisites()) {
                byKey.get(sd.key()).getPrerequisites().add(byKey.get(p));
            }
        }
        workflows.save(w);
    }

    // ------------------------------------------------------------------------------------------
    // history

    /**
     * Simulates completed visits over the past week by walking each workflow's
     * dependency graph.
     */
    private void seedHistory() {
        List<Workflow> all = workflows.findAll();
        int[] weights = { 30, 20, 12, 15, 6, 12, 5 }; // matches creation order above
        Map<String, Integer> tokenSeq = new HashMap<>();
        int created = 0;
        for (int daysAgo = HISTORY_DAYS; daysAgo >= 1; daysAgo--) {
            LocalDate day = LocalDate.now().minusDays(daysAgo);
            int visits = 18 + random.nextInt(20);
            for (int v = 0; v < visits; v++) {
                Workflow w = pickWeighted(all, weights);
                LocalDateTime start = day.atTime(8, 30).plusMinutes(weightedArrivalMinute());
                journeys.save(simulateJourney(w, start, tokenSeq));
                created++;
            }
        }
        log.info("Generated {} historical journeys over {} days", created, HISTORY_DAYS);
    }

    private Journey simulateJourney(Workflow w, LocalDateTime start, Map<String, Integer> tokenSeq) {
        Journey j = new Journey();
        j.setReferenceNo("QF-" + start.toLocalDate().toString().substring(2).replace("-", "")
                + "-H%03d".formatted(++historySeq));
        j.setCustomer(customers.get(random.nextInt(customers.size())));
        j.setWorkflow(w);
        j.setWorkflowName(w.getName());
        int p = random.nextInt(100);
        j.setPriority(p < 3 ? Priority.EMERGENCY : p < 13 ? Priority.PRIORITY : Priority.NORMAL);
        j.setChannel(random.nextInt(100) < 55 ? JourneyChannel.WALK_IN : JourneyChannel.ONLINE);
        j.backdate(start);

        int outcome = random.nextInt(100);
        // 88% completed, 7% cancelled part-way, 5% expired part-way
        int stopAfter = outcome < 88 ? Integer.MAX_VALUE : random.nextInt(Math.max(1, w.getSteps().size()));
        JourneyStatus finalStatus = outcome < 88 ? JourneyStatus.COMPLETED
                : outcome < 95 ? JourneyStatus.CANCELLED : JourneyStatus.EXPIRED;

        Map<WorkflowStep, JourneyStage> map = new LinkedHashMap<>();
        List<WorkflowStep> ordered = w.getSteps().stream()
                .sorted(Comparator.comparingInt(WorkflowStep::getStepOrder)).toList();
        int done = 0;
        LocalDateTime last = start;
        for (WorkflowStep ws : ordered) {
            JourneyStage s = new JourneyStage();
            s.setJourney(j);
            s.setService(ws.getService());
            s.setDepartment(ws.getService().getDepartment());
            s.setStepOrder(ws.getStepOrder());
            s.setPriorityRank(j.getPriority().rank());
            ws.getPrerequisites().forEach(pre -> s.getPrerequisites().add(map.get(pre)));
            map.put(ws, s);
            j.getStages().add(s);
            s.backdate(start);

            LocalDateTime ready = s.getPrerequisites().stream().map(JourneyStage::getCompletedAt)
                    .filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(start);
            if (done >= stopAfter
                    || s.getPrerequisites().stream().anyMatch(x -> x.getStatus() != StageStatus.COMPLETED)) {
                s.setStatus(StageStatus.CANCELLED);
                s.setStatusReason(
                        finalStatus == JourneyStatus.EXPIRED ? "Not completed by end of day" : "Cancelled by customer");
                continue;
            }
            String code = s.getDepartment().getCode();
            String seqKey = code + start.toLocalDate();
            int seq = tokenSeq.merge(seqKey, 1, Integer::sum);
            s.setTokenNumber("%s-%03d".formatted(code, seq));
            s.setQueuedAt(ready.plusMinutes(1 + random.nextInt(3)));
            int target = s.getService().getTargetWaitMinutes();
            int wait = (int) Math.max(1, Math
                    .round(target * (0.25 + random.nextDouble() * (j.getPriority() == Priority.NORMAL ? 1.05 : 0.4))));
            s.setCalledAt(s.getQueuedAt().plusMinutes(wait));
            if (random.nextInt(100) < 3) {
                s.setStatus(StageStatus.NO_SHOW);
                s.setStatusReason("Did not respond after 2 call(s)");
                stopAfter = done;
                continue;
            }
            List<ServiceCounter> options = countersByDept.get(code).stream().filter(c -> c.canServe(s.getService()))
                    .toList();
            s.setCounter(options.get(random.nextInt(options.size())));
            List<User> staff = staffByDept.get(code);
            s.setServedBy(staff.get(random.nextInt(staff.size())));
            s.setStartedAt(s.getCalledAt().plusSeconds(30 + random.nextInt(90)));
            double minutes = s.getService().getAvgServiceMinutes() * (0.6 + random.nextDouble() * 0.8);
            s.setCompletedAt(s.getStartedAt().plusSeconds(Math.round(minutes * 60)));
            s.setStatus(StageStatus.COMPLETED);
            last = last.isAfter(s.getCompletedAt()) ? last : s.getCompletedAt();
            done++;
        }
        boolean allDone = j.getStages().stream().allMatch(s -> s.getStatus() == StageStatus.COMPLETED);
        if (allDone) {
            j.setStatus(JourneyStatus.COMPLETED);
            j.setCompletedAt(last);
        } else {
            j.setStatus(finalStatus == JourneyStatus.COMPLETED ? JourneyStatus.EXPIRED : finalStatus);
            j.setCancelledAt(last.plusMinutes(5));
            j.setCancelReason(
                    j.getStatus() == JourneyStatus.EXPIRED ? "Not completed by end of day" : "Cancelled by customer");
        }
        return j;
    }

    /**
     * Arrival profile with morning and early-afternoon peaks (minutes after 08:30).
     */
    private int weightedArrivalMinute() {
        double r = random.nextDouble();
        double hour = r < 0.45 ? 0.5 + random.nextGaussian() * 0.9 + 1.2
                : r < 0.8 ? 4.5 + random.nextGaussian() * 0.9
                        : random.nextDouble() * 8;
        return (int) Math.max(0, Math.min(8 * 60, hour * 60));
    }

    private <T> T pickWeighted(List<T> items, int[] weights) {
        int total = 0;
        for (int i = 0; i < items.size(); i++)
            total += i < weights.length ? weights[i] : 5;
        int r = random.nextInt(total);
        for (int i = 0; i < items.size(); i++) {
            r -= i < weights.length ? weights[i] : 5;
            if (r < 0)
                return items.get(i);
        }
        return items.get(items.size() - 1);
    }
}
