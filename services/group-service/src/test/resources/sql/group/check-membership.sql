INSERT INTO groups (id, name, created_by, currency, created_ts)
VALUES (
    '11111111-1111-1111-1111-111111111111',
    'Test Group',
    '22222222-2222-2222-2222-222222222222',
    'USD',
    '2026-01-01T00:00:00Z'
);

INSERT INTO group_memberships (group_id, user_id, role, joined_ts)
VALUES (
    '11111111-1111-1111-1111-111111111111',
    '22222222-2222-2222-2222-222222222222',
    'OWNER',
    '2026-01-01T00:00:00Z'
);
