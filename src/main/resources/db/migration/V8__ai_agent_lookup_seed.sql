UPDATE sample_customer SET msisdn = '+15550100234' WHERE account_number = 'ACC-100234';
UPDATE sample_customer SET msisdn = '+15550100871' WHERE account_number = 'ACC-100871';
UPDATE sample_customer SET msisdn = '+15550100552' WHERE account_number = 'ACC-100552';

-- same account numbers the agent already speaks about; customer_id is the sample customer's id as text
INSERT INTO demo_account (account_no, customer_id, balance, currency, due_date)
SELECT a.account_number, c.id::text, a.balance, a.currency, a.due_date
FROM account a JOIN sample_customer c ON c.account_number = a.account_number;

INSERT INTO ai_agent_lookup (name, description, lookup_type, data_source, sql_query, url_template, request_headers, outputs, timeout_ms) VALUES
('Account balance (billing API)',
 'Asks the billing API (the mock endpoint served by this playground) for the balance of one of the caller''s accounts.',
 'URL_GET', NULL, NULL,
 'http://localhost:8080/mock/billing/accounts/{account_number}/balance?customer={customerId}',
 $j$[{"name":"Authorization","value":"Bearer demo-billing-token","secret":true},
     {"name":"Accept","value":"application/json","secret":false}]$j$::jsonb,
 $j$[{"name":"balance","path":"$.data.balance.amount"},
     {"name":"currency","path":"$.data.balance.currency"},
     {"name":"due_date","path":"$.data.nextDueDate"}]$j$::jsonb,
 3000),

('Account balance (SQL)',
 'Reads the balance of one of the caller''s accounts straight from the demo_account table.',
 'SQL', 'default',
 $q$SELECT a.balance AS balance, a.currency AS currency, a.due_date AS due_date FROM demo_account a WHERE a.account_no = :account_number AND a.customer_id = :customerId$q$,
 NULL, NULL,
 $j$[{"name":"balance","path":"balance"},
     {"name":"currency","path":"currency"},
     {"name":"due_date","path":"due_date"}]$j$::jsonb,
 3000),

('Package details',
 'Price, billing period and features of a TV package.',
 'SQL', 'default',
 $q$SELECT p.name AS package, p.monthly_price AS monthly_price, p.currency AS currency, p.billing_period AS billing_period, p.features AS features FROM tv_package p WHERE lower(p.name) = lower(:package_name)$q$,
 NULL, NULL,
 $j$[{"name":"package","path":"package"},
     {"name":"monthly_price","path":"monthly_price"},
     {"name":"currency","path":"currency"},
     {"name":"billing_period","path":"billing_period"},
     {"name":"features","path":"features"}]$j$::jsonb,
 3000),

('Package channels',
 'Number and names of the channels that come with a TV package.',
 'SQL', 'default',
 $q$SELECT p.name AS package, count(c.id) AS channel_count, string_agg(c.name, ', ' ORDER BY c.category, c.name) AS channels FROM tv_package p JOIN package_channel pc ON pc.package_id = p.id JOIN channel c ON c.id = pc.channel_id WHERE lower(p.name) = lower(:package_name) GROUP BY p.name$q$,
 NULL, NULL,
 $j$[{"name":"package","path":"package"},
     {"name":"channel_count","path":"channel_count"},
     {"name":"channels","path":"channels"}]$j$::jsonb,
 3000);

UPDATE backend_tool SET lookup_id = (SELECT id FROM ai_agent_lookup WHERE name = 'Account balance (billing API)') WHERE technical_name = 'check_account_balance';
UPDATE backend_tool SET lookup_id = (SELECT id FROM ai_agent_lookup WHERE name = 'Package details')              WHERE technical_name = 'get_package_details';
UPDATE backend_tool SET lookup_id = (SELECT id FROM ai_agent_lookup WHERE name = 'Package channels')             WHERE technical_name = 'list_package_channels';
