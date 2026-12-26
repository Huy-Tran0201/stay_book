package com.staybook.staybook.report;

import com.staybook.staybook.common.exception.BusinessException;
import com.staybook.staybook.user.User;
import com.staybook.staybook.user.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AdminReportController {
    private final ReportService reportService;
    private final UserRepository userRepository;
    private final Clock clock;
    private final MessageSource messageSource;

    public AdminReportController(ReportService reportService, UserRepository userRepository,
                                 Clock clock, MessageSource messageSource) {
        this.reportService = reportService;
        this.userRepository = userRepository;
        this.clock = clock;
        this.messageSource = messageSource;
    }

    @GetMapping("/admin/reports")
    public String reports(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                          LocalDate from,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                          LocalDate to,
                          Authentication authentication, Model model) {
        LocalDate today = LocalDate.now(clock);
        to = to == null ? today : to;
        from = from == null ? to.minusDays(29) : from;
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        try {
            User actor = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new BusinessException("admin.reports.access-denied"));
            ReportSummary report = reportService.generate(from, to, actor);
            model.addAttribute("report", report);
            model.addAttribute("occupancyLabels",
                report.dailyMetrics().stream().map(metric -> metric.date().toString()).toList());
            model.addAttribute("occupancyValues",
                report.dailyMetrics().stream().map(DailyReportMetric::occupancyPercent).toList());
            model.addAttribute("revenueLabels",
                report.monthlyMetrics().stream().map(MonthlyReportMetric::month).toList());
            model.addAttribute("revenueValues",
                report.monthlyMetrics().stream().map(MonthlyReportMetric::revenue).toList());
        } catch (BusinessException exception) {
            String message = messageSource.getMessage(exception.getMessage(), null,
                exception.getMessage(), LocaleContextHolder.getLocale());
            model.addAttribute("errorMessage", message);
        }
        return "admin/reports";
    }
}
