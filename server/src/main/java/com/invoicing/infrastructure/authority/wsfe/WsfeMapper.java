package com.invoicing.infrastructure.authority.wsfe;

import com.invoicing.application.port.out.AuthorityInvoicingPort.RegisteredVoucher;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.invoice.VatLine;
import com.invoicing.domain.invoice.AssociatedVoucher;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.ServicePeriod;
import com.invoicing.infrastructure.authority.wsfe.generated.AlicIva;
import com.invoicing.infrastructure.authority.wsfe.generated.ArrayOfAlicIva;
import com.invoicing.infrastructure.authority.wsfe.generated.ArrayOfCbteAsoc;
import com.invoicing.infrastructure.authority.wsfe.generated.ArrayOfErr;
import com.invoicing.infrastructure.authority.wsfe.generated.ArrayOfFECAEDetRequest;
import com.invoicing.infrastructure.authority.wsfe.generated.ArrayOfObs;
import com.invoicing.infrastructure.authority.wsfe.generated.CbteAsoc;
import com.invoicing.infrastructure.authority.wsfe.generated.FEAuthRequest;
import com.invoicing.infrastructure.authority.wsfe.generated.FECAECabRequest;
import com.invoicing.infrastructure.authority.wsfe.generated.FECAEDetRequest;
import com.invoicing.infrastructure.authority.wsfe.generated.FECAERequest;
import com.invoicing.infrastructure.authority.wsfe.generated.FECompConsResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Traducción entre el modelo propio y las clases JAXB de WSFEv1. */
final class WsfeMapper {

    private static final DateTimeFormatter AUTHORITY_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private WsfeMapper() {
    }

    static FEAuthRequest auth(AccessTicket ticket, DecryptedCredential credential) {
        FEAuthRequest auth = new FEAuthRequest();
        auth.setToken(ticket.token());
        auth.setSign(ticket.sign());
        auth.setCuit(credential.cuit());
        return auth;
    }

    static FECAERequest caeRequest(InvoiceData data, long number) {
        FECAECabRequest header = new FECAECabRequest();
        header.setCantReg(1);
        header.setPtoVta(data.pointOfSale());
        header.setCbteTipo(data.type().code());

        ArrayOfFECAEDetRequest details = new ArrayOfFECAEDetRequest();
        details.getFECAEDetRequest().add(detail(data, number));

        FECAERequest payload = new FECAERequest();
        payload.setFeCabReq(header);
        payload.setFeDetReq(details);
        return payload;
    }

    private static FECAEDetRequest detail(InvoiceData data, long number) {
        FECAEDetRequest detail = new FECAEDetRequest();
        detail.setConcepto(data.concept().code());
        detail.setDocTipo(data.receiver().documentType().code());
        detail.setDocNro(data.receiver().documentNumber());
        detail.setCondicionIVAReceptorId(data.receiver().vatConditionId());
        detail.setCbteDesde(number);
        detail.setCbteHasta(number);
        detail.setCbteFch(date(data.date()));

        detail.setImpTotal(amount(data.amounts().total()));
        detail.setImpTotConc(amount(data.amounts().untaxed()));
        detail.setImpNeto(amount(data.amounts().net()));
        detail.setImpOpEx(amount(data.amounts().exempt()));
        detail.setImpTrib(amount(data.amounts().otherTaxes()));
        detail.setImpIVA(amount(data.amounts().vat()));

        detail.setMonId(data.currency().code());
        detail.setMonCotiz(data.currency().exchangeRate().doubleValue());

        ServicePeriod period = data.servicePeriod();
        if (period != null) {
            detail.setFchServDesde(date(period.from()));
            detail.setFchServHasta(date(period.until()));
            detail.setFchVtoPago(date(period.paymentDueDate()));
        }
        // La autoridad fiscal rechaza la lista vacía: si no hay elementos, el nodo no se envía
        if (!data.vatBreakdown().isEmpty()) {
            ArrayOfAlicIva vat = new ArrayOfAlicIva();
            data.vatBreakdown().forEach(rate -> vat.getAlicIva().add(rate(rate)));
            detail.setIva(vat);
        }
        if (!data.associatedVouchers().isEmpty()) {
            ArrayOfCbteAsoc vouchers = new ArrayOfCbteAsoc();
            data.associatedVouchers().forEach(voucher -> vouchers.getCbteAsoc().add(voucher(voucher)));
            detail.setCbtesAsoc(vouchers);
        }
        return detail;
    }

    private static AlicIva rate(VatLine rate) {
        AlicIva vat = new AlicIva();
        vat.setId(rate.rate().code());
        vat.setBaseImp(amount(rate.taxableBase()));
        vat.setImporte(amount(rate.amount()));
        return vat;
    }

    private static CbteAsoc voucher(AssociatedVoucher voucher) {
        CbteAsoc cbte = new CbteAsoc();
        cbte.setTipo(voucher.type().code());
        cbte.setPtoVta(voucher.pointOfSale());
        cbte.setNro(voucher.number());
        if (voucher.issuerCuit() != null) {
            cbte.setCuit(voucher.issuerCuit().toString());
        }
        if (voucher.date() != null) {
            cbte.setCbteFch(date(voucher.date()));
        }
        return cbte;
    }

    static RegisteredVoucher voucher(FECompConsResponse entry) {
        return new RegisteredVoucher(
                entry.getCbteDesde(),
                entry.getDocTipo(),
                entry.getDocNro(),
                date(entry.getCbteFch()),
                BigDecimal.valueOf(entry.getImpTotal()),
                entry.getCodAutorizacion(),
                date(entry.getFchVto()));
    }

    static List<AuthorityMessage> errors(ArrayOfErr errors) {
        if (errors == null) {
            return List.of();
        }
        return errors.getErr().stream().map(e -> new AuthorityMessage(e.getCode(), e.getMsg())).toList();
    }

    static List<AuthorityMessage> observations(ArrayOfObs observations) {
        if (observations == null) {
            return List.of();
        }
        return observations.getObs().stream().map(o -> new AuthorityMessage(o.getCode(), o.getMsg())).toList();
    }

    static LocalDate date(String value) {
        return value == null || value.isBlank() ? null : LocalDate.parse(value.trim(), AUTHORITY_DATE);
    }

    private static String date(LocalDate date) {
        return AUTHORITY_DATE.format(date);
    }

    /** WSFE define los importes como xsd:double; con 2 decimales la conversión es exacta al serializar. */
    private static double amount(BigDecimal value) {
        return value.doubleValue();
    }
}
