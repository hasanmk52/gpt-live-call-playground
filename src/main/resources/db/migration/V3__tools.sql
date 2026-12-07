INSERT INTO backend_tool (technical_name, name, description, what_it_does, use_when, tool_type, parameters_schema) VALUES
 ('list_package_channels',
  'List channels in a package',
  'Shows which channels come with a package.',
  'Returns the channels that come with a package.',
  'The customer asks which channels come with a package.',
  'LOOKUP',
  '{
     "type": "object",
     "properties": {
       "package_name": { "type": "string", "description": "The package the customer asks about, for example Premium." }
     },
     "required": ["package_name"],
     "additionalProperties": false
   }'::jsonb),
 ('get_package_details',
  'Get package details',
  'Shows price, billing period and features of a package.',
  'Returns the monthly price, billing period, features and channel count of a package.',
  'The customer asks what a package costs, what it includes, or wants to compare packages.',
  'LOOKUP',
  '{
     "type": "object",
     "properties": {
       "package_name": { "type": "string", "description": "The package the customer asks about, for example Standard." }
     },
     "required": ["package_name"],
     "additionalProperties": false
   }'::jsonb),
 ('check_account_balance',
  'Check account balance',
  'Shows the amount owed on a customer account.',
  'Returns the current balance, due date and last payment of a customer account.',
  'The customer asks how much they owe, when their bill is due, or about their last payment.',
  'LOOKUP',
  '{
     "type": "object",
     "properties": {
       "account_number": { "type": "string", "description": "The customer account number, for example ACC-100234. It is in the customer info you were given." }
     },
     "required": ["account_number"],
     "additionalProperties": false
   }'::jsonb);
