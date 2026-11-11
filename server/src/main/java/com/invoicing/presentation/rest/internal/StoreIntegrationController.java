package com.invoicing.presentation.rest.internal;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.ConnectPaymentsUseCase.Status;
import com.invoicing.application.port.in.ConnectStoreUseCase;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.out.PaymentConnectionRepository.Settings;
import com.invoicing.domain.invoice.InvoiceConcept;
import com.invoicing.domain.invoice.VatRateKind;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.domain.message.Message;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** The company's Tiendanube store: installation of the app and how its orders are invoiced. */
@RestController
@RequestMapping(path = "/internal/integrations/tiendanube", produces = MediaType.APPLICATION_JSON_VALUE)
public class StoreIntegrationController {

    private final ConnectStoreUseCase stores;

    public StoreIntegrationController(ConnectStoreUseCase stores) {
        this.stores = stores;
    }

    @GetMapping
    public StatusResponse status(@AuthenticationPrincipal DashboardSession session) {
        return response(session);
    }

    @PostMapping(path = "/authorize", consumes = MediaType.APPLICATION_JSON_VALUE)
    public UrlResponse authorize(@AuthenticationPrincipal DashboardSession session, @RequestBody EnvironmentRequest payload) {
        return new UrlResponse(stores.installUrl(session, InternalDtos.parseEnvironment(payload.environment())));
    }

    @PostMapping(path = "/connect", consumes = MediaType.APPLICATION_JSON_VALUE)
    public StatusResponse connect(@AuthenticationPrincipal DashboardSession session, @RequestBody ConnectRequest payload) {
        stores.connect(session, payload.code(), payload.state());
        return response(session);
    }

    @PutMapping(path = "/settings", consumes = MediaType.APPLICATION_JSON_VALUE)
    public StatusResponse settings(@AuthenticationPrincipal DashboardSession session, @RequestBody SettingsRequest payload) {
        stores.updateSettings(session, InternalDtos.parseEnvironment(payload.environment()), new Settings(
                voucherType(payload.voucherType()), vatRate(payload.vatRate()),
                "services".equals(payload.concept()) ? InvoiceConcept.SERVICES : InvoiceConcept.PRODUCTS,
                payload.enabled() == null || payload.enabled(), true));
        return response(session);
    }

    @PostMapping("/disconnect")
    public StatusResponse disconnect(@AuthenticationPrincipal DashboardSession session) {
        stores.disconnect(session);
        return response(session);
    }

    private StatusResponse response(DashboardSession session) {
        return stores.status(session)
                .map(status -> StatusResponse.from(stores.available(), status))
                .orElse(new StatusResponse(stores.available(), false, null, null, null, null, null, false, null));
    }

    private static VoucherKind voucherType(String value) {
        if ("invoice_b".equals(value)) {
            return VoucherKind.INVOICE_B;
        }
        if (value == null || "invoice_c".equals(value)) {
            return VoucherKind.INVOICE_C;
        }
        throw new InvalidDataException("voucher_type", Message.of("payments.voucherType"));
    }

    private static VatRateKind vatRate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            BigDecimal rate = new BigDecimal(value);
            return Arrays.stream(VatRateKind.values()).filter(kind -> kind.percentage().compareTo(rate) == 0)
                    .findFirst()
                    .orElseThrow(() -> new InvalidDataException("vat_rate", Message.of("field.required", "vat_rate")));
        } catch (NumberFormatException e) {
            throw new InvalidDataException("vat_rate", Message.of("field.required", "vat_rate"));
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record EnvironmentRequest(String environment) {
    }

    /** @param state empty when the app was installed from the store's app market */
    @JsonNaming(SnakeCaseStrategy.class)
    record ConnectRequest(String code, String state) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record SettingsRequest(String environment, String voucherType, String vatRate, String concept, Boolean enabled) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record UrlResponse(String url) {
    }

    /** @param storeId the Tiendanube store number */
    @JsonNaming(SnakeCaseStrategy.class)
    record StatusResponse(boolean available, boolean connected, String storeId, String environment, String voucherType,
            String vatRate, String concept, boolean enabled, Instant connectedAt) {

        static StatusResponse from(boolean available, Status status) {
            Settings settings = status.settings();
            return new StatusResponse(available, true, status.accountId(),
                    status.environment().name().toLowerCase(Locale.ROOT),
                    settings.type().name().toLowerCase(Locale.ROOT),
                    settings.vatRate() == null ? null : settings.vatRate().percentage().stripTrailingZeros().toPlainString(),
                    settings.concept().name().toLowerCase(Locale.ROOT), settings.enabled(), status.connectedAt());
        }
    }
}
