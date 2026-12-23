-- Demo content for the V1.1 features: membership tiers, coupons, help content and customer segments.

INSERT INTO membership_tiers (id, name, min_spend, bonus_points_percent, benefits) VALUES
 ('a1000000-0000-0000-0000-000000000001', 'Bronze', 0,   0,  'Welcome to MORI. Earn points on every order.'),
 ('a1000000-0000-0000-0000-000000000002', 'Silver', 50,  5,  '5% extra points on every order.'),
 ('a1000000-0000-0000-0000-000000000003', 'Gold',   150, 10, '10% extra points on every order.');

INSERT INTO coupons (id, code, title, description, type, value, min_order, starts_at, ends_at, usage_limit, per_user_limit, member_only, listed) VALUES
 ('a2000000-0000-0000-0000-000000000001', 'WELCOME', 'Welcome coupon', '$1 off your next order of $3 or more.', 'FIXED_DISCOUNT', 1.00, 3.00, now() - interval '1 day', now() + interval '365 days', NULL, 1, FALSE, TRUE),
 ('a2000000-0000-0000-0000-000000000002', 'TEA15', '15% off milk tea', '15% off Brown Sugar Milk Tea.', 'PERCENT_DISCOUNT', 15, 0, now() - interval '1 day', now() + interval '90 days', 500, 2, FALSE, TRUE),
 ('a2000000-0000-0000-0000-000000000003', 'MEMBERS5', 'Members only', '$0.50 off for members with a linked card.', 'FIXED_DISCOUNT', 0.50, 0, now() - interval '1 day', now() + interval '90 days', NULL, 1, TRUE, FALSE);

INSERT INTO coupon_products (coupon_id, product_id) VALUES
 ('a2000000-0000-0000-0000-000000000002', 'e0000000-0000-0000-0000-000000000001');

INSERT INTO faq_items (question, answer, sort_order) VALUES
 ('How do I earn points?', 'You earn Membership Points and Reward Bubbles on every paid order. See the Rewards tab for your balance.', 1),
 ('How do I use a coupon?', 'Claim a coupon from the Coupons screen, then choose it at checkout. One coupon can be used per order.', 2),
 ('How do I pay with my MORI card?', 'Link your card in Profile > MORI Cards, then choose it as the payment method at checkout.', 3),
 ('My order is wrong or missing items', 'Open Help, choose Order problem and send us the details. We will reply in the app.', 4);

UPDATE app_config SET value = '{"phone":"+855 23 000 000","email":"help@mori.example","hours":"Every day, 8:00 - 21:00"}'::jsonb
 WHERE key = 'support.contact';

INSERT INTO customer_segments (id, name, description, rules) VALUES
 ('a3000000-0000-0000-0000-000000000001', 'Loyal regulars', 'Customers with 5 or more orders.', '{"minOrders": 5}'::jsonb),
 ('a3000000-0000-0000-0000-000000000002', 'Lapsed customers', 'Ordered before but nothing in the last 30 days.', '{"minOrders": 1, "inactiveDays": 30}'::jsonb),
 ('a3000000-0000-0000-0000-000000000003', 'New this month', 'Registered in the last 30 days.', '{"joinedWithinDays": 30}'::jsonb);
