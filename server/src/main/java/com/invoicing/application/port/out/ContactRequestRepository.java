package com.invoicing.application.port.out;

import com.invoicing.application.port.in.ContactUseCase.ContactRequest;
import java.util.List;

/** Messages sent from the contact form. */
public interface ContactRequestRepository {

    void save(String email, String message);

    List<ContactRequest> recent(int limit);
}
