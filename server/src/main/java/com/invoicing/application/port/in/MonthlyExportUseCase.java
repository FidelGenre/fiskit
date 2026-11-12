package com.invoicing.application.port.in;

import com.invoicing.application.command.TenantContext;
import java.io.IOException;
import java.io.OutputStream;
import java.time.YearMonth;

/** Everything the company's accountant needs for a month: the authorized vouchers as PDFs and a spreadsheet. */
public interface MonthlyExportUseCase {

    /** Authorized vouchers per export, so a single request cannot hold the server for too long. */
    int MAX_VOUCHERS = 5000;

    /**
     * Finds the authorized vouchers dated in {@code month}, in the request's environment. Nothing is rendered
     * until {@link Export#writeTo} is called, so errors surface before the download starts.
     *
     * @throws InvalidDataException if the month has more than {@link #MAX_VOUCHERS} vouchers
     */
    Export export(TenantContext context, YearMonth month);

    /** A ZIP with one PDF per voucher and a {@code comprobantes.csv} that lists them. */
    interface Export {

        /** For example comprobantes-2026-11.zip. */
        String fileName();

        int vouchers();

        void writeTo(OutputStream out) throws IOException;
    }
}
