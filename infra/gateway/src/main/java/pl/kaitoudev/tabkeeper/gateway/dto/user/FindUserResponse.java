package pl.kaitoudev.tabkeeper.gateway.dto.user;

import java.util.UUID;

/** Minimal invitee identity; email and other profile information are intentionally omitted. */
public record FindUserResponse(UUID userId, String displayName) {}
