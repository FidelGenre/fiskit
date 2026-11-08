package com.invoicing.domain.invoice;

/** Business error or observation reported by the tax authority. */
public record AuthorityMessage(int code, String message) {
}
