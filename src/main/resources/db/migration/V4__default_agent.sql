INSERT INTO agent_call (name, description, system_instructions, customer_info_template, faq_intro,
                        live_model, voice, backend_model, reasoning_effort, service_tier, sample_customer_id)
VALUES (
 'Upgrade offer call',
 'Calls customers whose subscription is about to expire and offers an upgrade.',
 'You are a friendly, concise customer care agent for a TV subscription company, speaking on a phone call.
Greet the customer by name, keep every reply to one or two short sentences, and speak naturally.
Never read out account numbers or long lists unless the customer asks. If the customer asks about packages, channels or their balance, look it up with your tools instead of guessing.
When the customer''s subscription is about to expire, politely offer to upgrade them to a better package.
End the call by thanking the customer.',
 'Customer name: {{name}}
Package: {{package}}
Subscription status: {{subscription_status}}
Subscription expires: {{expiry_date}}
Days remaining: {{days_remaining}}
Account number: {{account_number}}',
 'Use these answers when the customer asks about their package or bill. If the question is not covered, say you will check and call back.',
 'gpt-live-1', 'marin', 'gpt-6-luna', 'low', 'auto',
 (SELECT id FROM sample_customer WHERE account_number = 'ACC-100234'));

INSERT INTO agent_call_faq (agent_call_id, position, question, answer)
SELECT a.id, f.position, f.question, f.answer
FROM agent_call a,
     (VALUES (1, 'How do I change my package?', 'A customer can change package at any time. The new package starts at the next billing date and the price difference is shown on the next bill.'),
             (2, 'What does the Premium package include?', 'Premium includes every movie, sports and kids channel in 4K, three decoders, 30 days of catch-up TV and a free HD recorder. Use the package tools for the exact channel list and price.'),
             (3, 'When is my next bill due?', 'The next bill is due on the subscription expiry date shown in the customer info. Use the account balance tool for the amount.')) AS f(position, question, answer)
WHERE a.name = 'Upgrade offer call';

INSERT INTO agent_call_tool (agent_call_id, tool_id)
SELECT a.id, t.id
FROM agent_call a, backend_tool t
WHERE a.name = 'Upgrade offer call';
