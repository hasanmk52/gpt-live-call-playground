-- Packages --------------------------------------------------------------------------------------------------
INSERT INTO tv_package (name, description, monthly_price, currency, billing_period, features) VALUES
 ('Basic',      'Essential entertainment and news channels.',                         19.99, 'USD', 'monthly', 'HD channels; 1 decoder; catch-up TV for 24 hours'),
 ('Standard',   'Everything in Basic plus movies and lifestyle channels.',            34.99, 'USD', 'monthly', 'HD channels; 2 decoders; catch-up TV for 7 days; 1 streaming screen'),
 ('Premium',    'Our flagship package with every movie, sports and kids channel.',    59.99, 'USD', 'monthly', '4K channels; 3 decoders; catch-up TV for 30 days; 4 streaming screens; free HD recorder'),
 ('Sports Plus','Live sport from around the world, designed as an add-on bundle.',   29.99, 'USD', 'monthly', 'Live sports in HD; multi-view; 2 streaming screens'),
 ('Family',     'Kids, education and family movies for the whole household.',        24.99, 'USD', 'monthly', 'HD channels; parental controls; 2 decoders; catch-up TV for 7 days');

-- Channels --------------------------------------------------------------------------------------------------
INSERT INTO channel (name, category) VALUES
 ('News 24',          'News'),
 ('World Report',     'News'),
 ('Daily Drama',      'Entertainment'),
 ('Comedy Central Hub','Entertainment'),
 ('Reality TV',       'Entertainment'),
 ('Lifestyle Plus',   'Lifestyle'),
 ('Home & Garden',    'Lifestyle'),
 ('Foodie Channel',   'Lifestyle'),
 ('Cinema One',       'Movies'),
 ('Cinema Classics',  'Movies'),
 ('Action Movies HD', 'Movies'),
 ('Premiere Movies 4K','Movies'),
 ('Sports Live 1',    'Sports'),
 ('Sports Live 2',    'Sports'),
 ('Football Pass',    'Sports'),
 ('Racing Network',   'Sports'),
 ('Kids Zone',        'Kids'),
 ('Cartoon World',    'Kids'),
 ('Toddler TV',       'Kids'),
 ('Discovery Earth',  'Documentary'),
 ('History Now',      'Documentary'),
 ('Science Explorer', 'Documentary'),
 ('Music Hits',       'Music'),
 ('Rock Legends',     'Music'),
 ('Family Movies',    'Movies');

INSERT INTO package_channel (package_id, channel_id)
SELECT p.id, c.id FROM tv_package p JOIN channel c ON
  (p.name = 'Basic'       AND c.name IN ('News 24','World Report','Daily Drama','Comedy Central Hub','Music Hits'))
OR (p.name = 'Standard'    AND c.name IN ('News 24','World Report','Daily Drama','Comedy Central Hub','Music Hits',
                                          'Reality TV','Lifestyle Plus','Home & Garden','Foodie Channel','Cinema One','Discovery Earth','History Now'))
OR (p.name = 'Premium'     AND c.name IN ('News 24','World Report','Daily Drama','Comedy Central Hub','Music Hits',
                                          'Reality TV','Lifestyle Plus','Home & Garden','Foodie Channel','Cinema One','Discovery Earth','History Now',
                                          'Cinema Classics','Action Movies HD','Premiere Movies 4K','Sports Live 1','Sports Live 2',
                                          'Kids Zone','Cartoon World','Science Explorer','Rock Legends'))
OR (p.name = 'Sports Plus' AND c.name IN ('Sports Live 1','Sports Live 2','Football Pass','Racing Network'))
OR (p.name = 'Family'      AND c.name IN ('Kids Zone','Cartoon World','Toddler TV','Family Movies','Science Explorer','Discovery Earth'));

-- Customers / accounts ----------------------------------------------------------------------------------------
-- Expiry dates are relative to the migration date so "days remaining" looks realistic when the demo is first run.
INSERT INTO sample_customer (label, name, package_name, subscription_status, expiry_date, account_number) VALUES
 ('Sample Customer (Premium)',  'Sample Customer', 'Premium',  'Active',          CURRENT_DATE + 28, 'ACC-100234'),
 ('Maria Santos (Basic)',       'Maria Santos',    'Basic',    'Expiring soon',   CURRENT_DATE + 5,  'ACC-100871'),
 ('Daniel Okafor (Standard)',   'Daniel Okafor',   'Standard', 'Payment overdue', CURRENT_DATE - 3,  'ACC-100552');

INSERT INTO account (account_number, holder_name, balance, currency, due_date, last_payment, last_payment_date) VALUES
 ('ACC-100234', 'Sample Customer', 0.00,  'USD', CURRENT_DATE + 28, 59.99, CURRENT_DATE - 2),
 ('ACC-100871', 'Maria Santos',    19.99, 'USD', CURRENT_DATE + 5,  19.99, CURRENT_DATE - 25),
 ('ACC-100552', 'Daniel Okafor',   69.98, 'USD', CURRENT_DATE - 3,  34.99, CURRENT_DATE - 58);
