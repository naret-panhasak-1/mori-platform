-- Demo membership cards (unlinked). Link them in the app with the card number and PIN 1234.
--   4000000000000001  balance 25.00
--   4000000000000002  balance 10.00
INSERT INTO membership_cards (card_hash, last4, balance, pin_hash) VALUES
 ('0b6125dafe1864974a5a87b51a34124f82913eef3029bbbd7ead4199a1589922', '0001', 25.00, '$2b$12$aCZ3FSpUoFGYvDjNqDBvaecgQirhdmmw0aVETJbcxJWB0Y7MUjUGW'),
 ('acd08f29a41f2e55ab0c4f774b1562b03ff01a905ed5b100f4facd43af572b1b', '0002', 10.00, '$2b$12$aCZ3FSpUoFGYvDjNqDBvaecgQirhdmmw0aVETJbcxJWB0Y7MUjUGW');

INSERT INTO rewards (id, name, description, cost_bubbles, type, value) VALUES
 ('90000000-0000-0000-0000-000000000001', 'Free topping', 'One topping on the house.', 10, 'FREE_TOPPING', 0),
 ('90000000-0000-0000-0000-000000000002', '$1 discount', 'Take $1 off your order.', 20, 'FIXED_DISCOUNT', 1.00),
 ('90000000-0000-0000-0000-000000000003', 'Free drink', 'Your cheapest drink is free.', 50, 'FREE_DRINK', 0);

-- Demo only: earn 10 bubbles per $1 so rewards can be redeemed after one or two test orders.
UPDATE loyalty_rules SET bubbles_per_unit = 10;
