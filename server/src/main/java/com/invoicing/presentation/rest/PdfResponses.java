package com.invoicing.presentation.rest;

import com.invoicing.application.port.in.InvoiceDocumentUseCase.Document;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** A voucher PDF as a download, shown inline by browsers. */
public final class PdfResponses {

    private PdfResponses() {
    }

    public static ResponseEntity<byte[]> of(Document document) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(document.fileName()).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(document.content());
    }
}
