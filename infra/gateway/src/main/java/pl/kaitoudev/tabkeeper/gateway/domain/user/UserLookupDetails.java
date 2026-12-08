package pl.kaitoudev.tabkeeper.gateway.domain.user;

import java.util.UUID;

/** Minimal identity returned by an exact-email lookup, independent of HTTP response mapping. */
public record UserLookupDetails(UUID userId, String displayName) {}
