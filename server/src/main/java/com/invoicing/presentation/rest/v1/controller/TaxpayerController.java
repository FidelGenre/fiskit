package com.invoicing.presentation.rest.v1.controller;

import com.invoicing.application.port.in.LookupTaxpayerUseCase;
import com.invoicing.application.port.in.ResourceNotFoundException;
import com.invoicing.domain.invoice.Taxpayer;
import com.invoicing.domain.message.Message;
import com.invoicing.presentation.rest.error.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Locale;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

@RestController
@RequestMapping(path = "/v1/taxpayers", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Taxpayers", description = "Look up a CUIT in the ARCA registry.")
public class TaxpayerController {

    private final LookupTaxpayerUseCase lookup;

    public TaxpayerController(LookupTaxpayerUseCase lookup) {
        this.lookup = lookup;
    }

    @Operation(operationId = "getTaxpayer", summary = "Look up a CUIT",
            description = """
                    Name, fiscal address and VAT condition of a CUIT, from the ARCA registry (constancia de
                    inscripción). `receiver_vat_condition_id` is the value to send as receiver.vat_condition_id,
                    and `voucher_letter_for_registered_issuer` the letter a VAT-registered issuer uses (A or B);
                    a monotributista always issues C. Works with test and live keys.""")
    @ApiResponse(responseCode = "200", description = "The taxpayer.",
            content = @Content(schema = @Schema(implementation = TaxpayerResponse.class)))
    @ApiResponse(responseCode = "400", description = "The CUIT is not valid.",
            content = @Content(schema = @Schema(implementation = ApiError.Envelope.class)))
    @ApiResponse(responseCode = "404", description = "The CUIT is not in the registry.",
            content = @Content(schema = @Schema(implementation = ApiError.Envelope.class)))
    @ApiResponse(responseCode = "503", description = "The registry cannot be queried right now; retry later.",
            content = @Content(schema = @Schema(implementation = ApiError.Envelope.class)))
    @GetMapping("/{cuit}")
    public TaxpayerResponse get(@PathVariable String cuit) {
        long number = parse(cuit);
        return lookup.find(number)
                .map(TaxpayerResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException(Message.of("taxpayer.notFound", cuit)));
    }

    /** Accepts 20123456786 or 20-12345678-6. */
    private static long parse(String cuit) {
        String digits = cuit.replace("-", "");
        if (!digits.matches("\\d{11}")) {
            throw new com.invoicing.application.port.in.InvalidDataException("cuit", Message.of("cuit.invalid"));
        }
        return Long.parseLong(digits);
    }

    @JsonNaming(SnakeCaseStrategy.class)
    public record TaxpayerResponse(
            String object,
            long cuit,
            String name,
            @Schema(allowableValues = {"person", "company"}) String type,
            boolean active,
            @Schema(allowableValues = {"registered", "monotributo", "exempt", "not_registered"}) String vatCondition,
            @Schema(description = "The value for receiver.vat_condition_id when invoicing this CUIT.") int receiverVatConditionId,
            @Schema(description = "The letter a VAT-registered issuer uses: A for VAT-registered and monotributo receivers, B otherwise.") String voucherLetterForRegisteredIssuer,
            String monotributoCategory,
            Address address) {

        public static TaxpayerResponse from(Taxpayer taxpayer) {
            Taxpayer.Address address = taxpayer.address();
            return new TaxpayerResponse("taxpayer", taxpayer.cuit(), taxpayer.name(),
                    taxpayer.legal() ? "company" : "person", taxpayer.active(),
                    taxpayer.vatCondition().name().toLowerCase(Locale.ROOT),
                    taxpayer.vatCondition().receiverConditionId(),
                    taxpayer.vatCondition() == Taxpayer.VatCondition.REGISTERED
                            || taxpayer.vatCondition() == Taxpayer.VatCondition.MONOTRIBUTO ? "A" : "B",
                    taxpayer.monotributoCategory(),
                    address == null ? null
                            : new Address(address.street(), address.city(), address.province(), address.postalCode()));
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    public record Address(String street, String city, String province, String postalCode) {
    }
}
