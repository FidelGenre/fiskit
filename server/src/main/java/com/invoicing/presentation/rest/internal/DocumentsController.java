package com.invoicing.presentation.rest.internal;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.InvoiceDocumentUseCase;
import com.invoicing.domain.invoice.IssuerProfile;
import com.invoicing.domain.invoice.IssuerProfile.VatCondition;
import com.invoicing.domain.message.Message;
import com.invoicing.presentation.rest.PdfResponses;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** Printed vouchers from the dashboard, and the company's data they show. */
@RestController
@RequestMapping(path = "/internal/documents", produces = MediaType.APPLICATION_JSON_VALUE)
public class DocumentsController {

    private final InvoiceDocumentUseCase documents;
    private final com.invoicing.application.port.in.LookupTaxpayerUseCase taxpayers;
    private final com.invoicing.application.port.in.MonthlyExportUseCase exports;

    public DocumentsController(InvoiceDocumentUseCase documents,
            com.invoicing.application.port.in.LookupTaxpayerUseCase taxpayers,
            com.invoicing.application.port.in.MonthlyExportUseCase exports) {
        this.exports = exports;
        this.documents = documents;
        this.taxpayers = taxpayers;
    }

    /** A CUIT in the ARCA registry, to fill in the company's data with one click. */
    @GetMapping("/taxpayers/{cuit}")
    public com.invoicing.presentation.rest.v1.controller.TaxpayerController.TaxpayerResponse taxpayer(
            @PathVariable long cuit) {
        return taxpayers.find(cuit)
                .map(com.invoicing.presentation.rest.v1.controller.TaxpayerController.TaxpayerResponse::from)
                .orElseThrow(() -> new com.invoicing.application.port.in.ResourceNotFoundException(
                        Message.of("taxpayer.notFound", cuit)));
    }

    @GetMapping(path = "/invoices/{id}/pdf", produces = {MediaType.APPLICATION_PDF_VALUE, MediaType.APPLICATION_JSON_VALUE})
    public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal DashboardSession session, @PathVariable UUID id,
            @RequestParam(name = "environment", defaultValue = "live") String environment) {
        return PdfResponses.of(documents.pdf(
                new TenantContext(session.tenantId(), InternalDtos.parseEnvironment(environment)), id));
    }

    @org.springframework.web.bind.annotation.PostMapping(path = "/invoices/{id}/email", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<EmailSent> email(@AuthenticationPrincipal DashboardSession session, @PathVariable UUID id,
            @RequestParam(name = "environment", defaultValue = "live") String environment,
            @RequestBody EmailRequest payload) {
        String to = documents.email(new TenantContext(session.tenantId(), InternalDtos.parseEnvironment(environment)),
                id, payload.email());
        return ResponseEntity.accepted().body(new EmailSent(to));
    }

    /**
     * The month's authorized vouchers for the accountant: a ZIP with their PDFs and a spreadsheet.
     *
     * @param month for example 2026-11
     */
    @GetMapping(path = "/export", produces = {"application/zip", MediaType.APPLICATION_JSON_VALUE})
    public void export(@AuthenticationPrincipal DashboardSession session,
            @RequestParam(name = "environment", defaultValue = "live") String environment,
            @RequestParam(name = "month") String month, jakarta.servlet.http.HttpServletResponse response)
            throws java.io.IOException {
        java.time.YearMonth period;
        try {
            period = java.time.YearMonth.parse(month);
        } catch (java.time.format.DateTimeParseException e) {
            throw new InvalidDataException("month", Message.of("export.month.invalid"));
        }
        // Found before anything is written, so an error still answers as JSON
        var export = exports.export(new TenantContext(session.tenantId(), InternalDtos.parseEnvironment(environment)),
                period);
        response.setContentType("application/zip");
        response.setHeader(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                org.springframework.http.ContentDisposition.attachment().filename(export.fileName()).build().toString());
        response.setHeader(org.springframework.http.HttpHeaders.CACHE_CONTROL, "private, no-store");
        export.writeTo(response.getOutputStream());
    }

    record EmailRequest(String email) {
    }

    record EmailSent(String email) {
    }

    /** The company's data; every field null if it was never filled in. */
    @GetMapping("/issuer-profile")
    public ProfileResponse profile(@AuthenticationPrincipal DashboardSession session) {
        return documents.profile(session.tenantId()).map(ProfileResponse::from).orElse(ProfileResponse.EMPTY);
    }

    @PutMapping(path = "/issuer-profile", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ProfileResponse save(@AuthenticationPrincipal DashboardSession session, @RequestBody ProfileRequest payload) {
        return ProfileResponse.from(documents.saveProfile(session.tenantId(), new IssuerProfile(
                payload.legalName(), payload.tradeName(), payload.address(), vatCondition(payload.vatCondition()),
                payload.grossIncome(), payload.activityStart())));
    }

    private static VatCondition vatCondition(String value) {
        if (value == null || value.isBlank()) {
            throw new InvalidDataException("vat_condition", Message.of("field.required", "vat_condition"));
        }
        try {
            return VatCondition.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new InvalidDataException("vat_condition", Message.of("field.required", "vat_condition"));
        }
    }

    /** Email notices for live invoices: a copy of each one and alerts when one fails. */
    @GetMapping("/notifications")
    public NotificationsBody notifications(@AuthenticationPrincipal DashboardSession session) {
        return NotificationsBody.from(documents.notifications(session.tenantId()));
    }

    @PutMapping(path = "/notifications", consumes = MediaType.APPLICATION_JSON_VALUE)
    public NotificationsBody saveNotifications(@AuthenticationPrincipal DashboardSession session,
            @RequestBody NotificationsBody payload) {
        return NotificationsBody.from(documents.saveNotifications(session.tenantId(), new com.invoicing.application.port.out.NotificationSettingsRepository.Settings(
                payload.invoiceCopies(), payload.copyEmail(), payload.failureAlerts())));
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record NotificationsBody(boolean invoiceCopies, String copyEmail, boolean failureAlerts) {

        static NotificationsBody from(com.invoicing.application.port.out.NotificationSettingsRepository.Settings settings) {
            return new NotificationsBody(settings.invoiceCopies(), settings.copyEmail(), settings.failureAlerts());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ProfileRequest(String legalName, String tradeName, String address, String vatCondition,
            String grossIncome, LocalDate activityStart) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ProfileResponse(String legalName, String tradeName, String address, String vatCondition,
            String grossIncome, LocalDate activityStart) {

        static final ProfileResponse EMPTY = new ProfileResponse(null, null, null, null, null, null);

        static ProfileResponse from(IssuerProfile profile) {
            return new ProfileResponse(profile.legalName(), profile.tradeName(), profile.address(),
                    profile.vatCondition().name().toLowerCase(Locale.ROOT), profile.grossIncome(),
                    profile.activityStart());
        }
    }
}
