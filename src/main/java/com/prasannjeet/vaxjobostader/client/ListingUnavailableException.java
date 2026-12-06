package com.prasannjeet.vaxjobostader.client;

import java.io.IOException;

/**
 * Momentum no longer serves this listing: it answers 404, or 400 with
 * subcode {@code NotAvailable} ("Ad not available"), once an ad is withdrawn
 * or its application window has closed. Permanent, unlike other IOExceptions,
 * so callers end the listing instead of retrying it.
 */
public class ListingUnavailableException extends IOException {

    public ListingUnavailableException(String listingId, int status) {
        super("Listing " + listingId + " is no longer available upstream (HTTP " + status + ")");
    }
}
