package com.invoicing.infrastructure.authority.registry;

import static org.assertj.core.api.Assertions.assertThat;

import com.invoicing.domain.invoice.Taxpayer;
import com.invoicing.infrastructure.authority.registry.generated.Categoria;
import com.invoicing.infrastructure.authority.registry.generated.DatosGenerales;
import com.invoicing.infrastructure.authority.registry.generated.DatosMonotributo;
import com.invoicing.infrastructure.authority.registry.generated.DatosRegimenGeneral;
import com.invoicing.infrastructure.authority.registry.generated.Domicilio;
import com.invoicing.infrastructure.authority.registry.generated.ErrorConstancia;
import com.invoicing.infrastructure.authority.registry.generated.Impuesto;
import com.invoicing.infrastructure.authority.registry.generated.PersonaReturn;
import org.junit.jupiter.api.Test;

class RegistrySoapClientTest {

    @Test
    void aMonotributistaPersonWithAddress() {
        PersonaReturn persona = new PersonaReturn();
        DatosGenerales general = general("FISICA", null, "PEREZ", "JUAN");
        Domicilio address = new Domicilio();
        address.setDireccion("SAN MARTIN 50");
        address.setLocalidad("PARANA");
        address.setDescripcionProvincia("ENTRE RIOS");
        address.setCodPostal("3100");
        general.setDomicilioFiscal(address);
        persona.setDatosGenerales(general);
        DatosMonotributo monotributo = new DatosMonotributo();
        Categoria category = new Categoria();
        category.setDescripcionCategoria("H LOCACIONES DE SERVICIO");
        monotributo.setCategoriaMonotributo(category);
        persona.setDatosMonotributo(monotributo);

        Taxpayer taxpayer = RegistrySoapClient.toTaxpayer(20123456786L, persona);

        assertThat(taxpayer.name()).isEqualTo("PEREZ JUAN");
        assertThat(taxpayer.legal()).isFalse();
        assertThat(taxpayer.active()).isTrue();
        assertThat(taxpayer.vatCondition()).isEqualTo(Taxpayer.VatCondition.MONOTRIBUTO);
        assertThat(taxpayer.vatCondition().receiverConditionId()).isEqualTo(6);
        assertThat(taxpayer.monotributoCategory()).isEqualTo("H LOCACIONES DE SERVICIO");
        assertThat(taxpayer.address()).isEqualTo(new Taxpayer.Address("SAN MARTIN 50", "PARANA", "ENTRE RIOS", "3100"));
    }

    @Test
    void aCompanyRegisteredForVat() {
        PersonaReturn persona = new PersonaReturn();
        persona.setDatosGenerales(general("JURIDICA", "ACME SA", null, null));
        persona.setDatosRegimenGeneral(regime(30, "ACTIVO"));

        Taxpayer taxpayer = RegistrySoapClient.toTaxpayer(30712345671L, persona);

        assertThat(taxpayer.name()).isEqualTo("ACME SA");
        assertThat(taxpayer.legal()).isTrue();
        assertThat(taxpayer.vatCondition()).isEqualTo(Taxpayer.VatCondition.REGISTERED);
        assertThat(taxpayer.address()).isNull();
    }

    @Test
    void exemptInactiveTaxesAndRegistrationErrors() {
        PersonaReturn exempt = new PersonaReturn();
        exempt.setDatosGenerales(general("JURIDICA", "FUNDACION", null, null));
        exempt.setDatosRegimenGeneral(regime(32, "ACTIVO"));
        assertThat(RegistrySoapClient.toTaxpayer(30712345671L, exempt).vatCondition())
                .isEqualTo(Taxpayer.VatCondition.EXEMPT);

        PersonaReturn dropped = new PersonaReturn();
        dropped.setDatosGenerales(general("FISICA", null, "GOMEZ", "ANA"));
        dropped.setDatosRegimenGeneral(regime(30, "BAJA"));
        assertThat(RegistrySoapClient.toTaxpayer(27123456780L, dropped).vatCondition())
                .isEqualTo(Taxpayer.VatCondition.NOT_REGISTERED);

        PersonaReturn withError = new PersonaReturn();
        ErrorConstancia error = new ErrorConstancia();
        error.setApellido("LOPEZ");
        error.setNombre("LUIS");
        withError.setErrorConstancia(error);
        Taxpayer onlyName = RegistrySoapClient.toTaxpayer(20111111112L, withError);
        assertThat(onlyName.name()).isEqualTo("LOPEZ LUIS");
        assertThat(onlyName.vatCondition()).isEqualTo(Taxpayer.VatCondition.NOT_REGISTERED);
    }

    private static DatosGenerales general(String type, String company, String lastName, String firstName) {
        DatosGenerales general = new DatosGenerales();
        general.setTipoPersona(type);
        general.setRazonSocial(company);
        general.setApellido(lastName);
        general.setNombre(firstName);
        general.setEstadoClave("ACTIVO");
        return general;
    }

    private static DatosRegimenGeneral regime(int taxId, String state) {
        DatosRegimenGeneral regime = new DatosRegimenGeneral();
        Impuesto tax = new Impuesto();
        tax.setIdImpuesto(taxId);
        tax.setEstadoImpuesto(state);
        regime.getImpuesto().add(tax);
        return regime;
    }
}
