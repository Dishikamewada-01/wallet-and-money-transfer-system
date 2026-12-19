-- SYSTEM wallet (the bank pool, no user)
INSERT INTO wallets (user_id, balance, currency, status, is_system)
VALUES (NULL, 0.00, 'INR', 'ACTIVE', TRUE);

-- Default transfer rules
INSERT INTO transfer_rules (rule_type, value, active) VALUES
    ('PER_TXN_LIMIT', 50000.00, TRUE),
    ('DAILY_LIMIT',  100000.00, TRUE),
    ('MIN_BALANCE',       0.00, TRUE);