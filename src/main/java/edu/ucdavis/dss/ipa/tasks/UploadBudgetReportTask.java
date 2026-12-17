package edu.ucdavis.dss.ipa.tasks;

import edu.ucdavis.dss.ipa.api.components.budget.views.factories.BudgetViewFactory;
import edu.ucdavis.dss.ipa.api.components.workloadSummaryReport.views.factories.WorkloadSummaryReportViewFactory;
import edu.ucdavis.dss.ipa.entities.BudgetScenario;
import edu.ucdavis.dss.ipa.entities.WorkloadAssignment;
import edu.ucdavis.dss.ipa.entities.WorkloadSnapshot;
import edu.ucdavis.dss.ipa.repositories.BudgetScenarioRepository;
import edu.ucdavis.dss.ipa.services.ScheduleService;
import edu.ucdavis.dss.ipa.services.WorkloadAssignmentService;
import edu.ucdavis.dss.ipa.services.WorkloadSnapshotService;
import edu.ucdavis.dss.ipa.utilities.EmailService;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;


/**
 * Daily dump of Budget Requests and corresponding Workload Snapshots to Box folder
 * FY 26-27: Live Data scenarios, Approved requests, Live Data workload, and Approved Workload Snapshots
 * FY 27-28: latest Budget Requests and latest Workload Snapshots
 */
@Service
@Profile({"production", "staging", "development"})
public class UploadBudgetReportTask {
    private static boolean runningTask = false; /* flag to avoid multiple concurrent tasks */
    private static final long CURRENT_YEAR = 2026L; /* FY 26-27 */
    private static final long NEXT_YEAR = 2027L; /* FY 27-28 */
    private static final List<Long> WORKGROUP_IDS =
        List.of(24L, 82L, 18L, 19L, 83L, 64L, 84L, 12L, 81L, 25L, 42L, 41L, 61L, 37L, 36L, 60L, 58L, 48L, 49L, 39L,
            38L, 50L, 51L, 45L, 40L, 16L, 66L, 69L, 46L, 53L, 59L, 65L, 76L, 89L, 54L, 14L, 56L, 17L, 28L, 43L, 78L,
            93L, 94L, 95L, 96L, 97L, 67L, 99L, 100L);
    private final Logger log = LoggerFactory.getLogger("UploadBudgetReportTask");
    @Value("${BOX_UPLOAD_EMAIL:}")
    String boxUploadEmail;
    @Inject
    private EmailService emailService;
    @Inject
    private BudgetViewFactory budgetViewFactory;
    @Inject
    private BudgetScenarioRepository budgetScenarioRepository;
    @Inject
    private WorkloadSnapshotService workloadSnapshotService;
    @Inject
    private WorkloadSummaryReportViewFactory workloadSummaryReportViewFactory;
    @Inject
    private WorkloadAssignmentService workloadAssignmentService;
    @Inject
    private ScheduleService scheduleService;


    // Run every night at 10pm
    @Scheduled(cron = "0 0 22 ? * MON-FRI", zone = "America/Los_Angeles")
    @Transactional
    public void uploadBudgetReport() {
        if (runningTask) {
            log.debug("uploadBudgetReport() won't run: task already running");
            return;
        } else {
            log.debug("uploadBudgetReport() will run: task not already running");
        }
        runningTask = true;

        if (boxUploadEmail.isBlank()) {
            log.debug("uploadBudgetReport() won't run: BOX_UPLOAD_EMAIL is not configured");
            runningTask = false;
            return;
        }

        try {
            List<BudgetScenario> liveDataScenarios = new ArrayList<>();
            List<BudgetScenario> approvedBudgetRequests = new ArrayList<>();
            List<BudgetScenario> latestNextYearBudgetRequests = new ArrayList<>();
            List<WorkloadAssignment> liveWorkloadAssignments = new ArrayList<>();
            List<WorkloadSnapshot> approvedWorkloadSnapshots = new ArrayList<>();
            List<WorkloadSnapshot> latestNextYearWorkloadSnapshots = new ArrayList<>();

            for (Long workgroupId : WORKGROUP_IDS) {
                // repository query avoids refreshing the Live Data scenario
                List<BudgetScenario> budgetScenarios =
                    budgetScenarioRepository.findbyWorkgroupIdAndYear(workgroupId, CURRENT_YEAR);

                budgetScenarios.stream().filter(bs -> Boolean.TRUE.equals(bs.getFromLiveData())).findFirst()
                    .ifPresent(liveDataScenarios::add);

                budgetScenarios.stream().filter(BudgetScenario::getApproved).findFirst()
                    .ifPresent(approvedBudgetRequests::add);

                List<BudgetScenario> nextYearBudgetScenarios =
                    budgetScenarioRepository.findbyWorkgroupIdAndYear(workgroupId, NEXT_YEAR);

                nextYearBudgetScenarios.stream().filter(BudgetScenario::getIsBudgetRequest)
                    .max(Comparator.comparing(BudgetScenario::getCreationDate))
                    .ifPresent(latestNextYearBudgetRequests::add);

                // generateWorkloadAssignments() fails if the workgroup has no schedule for the year
                if (scheduleService.findByWorkgroupIdAndYear(workgroupId, CURRENT_YEAR) != null) {
                    liveWorkloadAssignments.addAll(
                        workloadAssignmentService.generateWorkloadAssignments(workgroupId, CURRENT_YEAR, true));
                }

                List<WorkloadSnapshot> workloadSnapshots =
                    workloadSnapshotService.findByWorkgroupIdAndYear(workgroupId, CURRENT_YEAR);

                // each workload snapshot belongs to the budget request it was created with
                workloadSnapshots.stream().filter(ws -> ws.getBudgetScenario().getApproved()).findFirst()
                    .ifPresent(approvedWorkloadSnapshots::add);

                List<WorkloadSnapshot> nextYearWorkloadSnapshots =
                    workloadSnapshotService.findByWorkgroupIdAndYear(workgroupId, NEXT_YEAR);

                nextYearWorkloadSnapshots.stream().max(Comparator.comparing(WorkloadSnapshot::getCreatedAt))
                    .ifPresent(latestNextYearWorkloadSnapshots::add);
            }

            byte[] liveDataReport = budgetViewFactory.createBudgetExcelView(liveDataScenarios).toByteArray();
            byte[] approvedReport = budgetViewFactory.createBudgetExcelView(approvedBudgetRequests).toByteArray();
            byte[] nextYearReport = budgetViewFactory.createBudgetExcelView(latestNextYearBudgetRequests).toByteArray();
            byte[] liveWorkloadReport =
                workloadSummaryReportViewFactory.generateWorkloadSummaryReportBytesFromAssignments(liveWorkloadAssignments);
            byte[] approvedWorkloadReport = createWorkloadReport(approvedWorkloadSnapshots);
            byte[] nextYearWorkloadReport = createWorkloadReport(latestNextYearWorkloadSnapshots);

            sendSpreadsheet("Budget Report Upload", "Budget Report Download_FY26-27 Live Data.xlsx", liveDataReport);
            sendSpreadsheet("Budget Report Upload", "Budget Report Download_FY26-27 Approved.xlsx", approvedReport);
            sendSpreadsheet("Workload Snapshot Upload", "26-27 Workload Approved Snapshot.xlsx", approvedWorkloadReport);
            sendSpreadsheet("Workload Snapshot Upload", "26-27 Workload Live Data.xlsx", liveWorkloadReport);
            sendSpreadsheet("Budget Report Upload", "Budget Report Download_FY27-28 Initial.xlsx", nextYearReport);
            sendSpreadsheet("Workload Snapshot Upload", "27-28 Workload Initial Snapshot.xlsx", nextYearWorkloadReport);
        } catch (Exception e) {
            log.debug("Could not complete uploadBudgetReport()");
            e.printStackTrace();
        } finally {
            runningTask = false;
            log.debug("uploadBudgetReport() completed");
        }
    }

    private byte[] createWorkloadReport(List<WorkloadSnapshot> workloadSnapshots) {
        List<WorkloadAssignment> workloadAssignments = new ArrayList<>();

        for (WorkloadSnapshot workloadSnapshot : workloadSnapshots) {
            workloadAssignments.addAll(workloadAssignmentService.findByWorkloadSnapshotId(workloadSnapshot.getId()));
        }

        return workloadSummaryReportViewFactory.generateWorkloadSummaryReportBytesFromAssignments(workloadAssignments);
    }

    private void sendSpreadsheet(String subject, String fileName, byte[] spreadsheet) {
        emailService.send(boxUploadEmail, "Intentionally blank", subject, fileName,
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", spreadsheet);
    }
}
