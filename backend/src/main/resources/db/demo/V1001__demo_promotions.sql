INSERT INTO promotions (id, title, description, type, value, min_order, member_only, usage_limit, starts_at, ends_at) VALUES
 ('a0000000-0000-0000-0000-000000000001', '10% off your order', 'Get 10% off orders of $5 or more.', 'PERCENT_DISCOUNT', 10, 5.00, FALSE, NULL, now() - interval '1 day', now() + interval '365 days'),
 ('a0000000-0000-0000-0000-000000000002', '$1 off', 'Take $1 off any order of $3 or more.', 'FIXED_DISCOUNT', 1.00, 3.00, FALSE, NULL, now() - interval '1 day', now() + interval '365 days'),
 ('a0000000-0000-0000-0000-000000000003', 'Free topping', 'One free topping on every drink.', 'FREE_TOPPING', 0, 0, FALSE, NULL, now() - interval '1 day', now() + interval '365 days'),
 ('a0000000-0000-0000-0000-000000000004', '50 bonus points', 'Earn 50 bonus points on orders of $5 or more.', 'BONUS_POINTS', 50, 5.00, FALSE, NULL, now() - interval '1 day', now() + interval '365 days');
