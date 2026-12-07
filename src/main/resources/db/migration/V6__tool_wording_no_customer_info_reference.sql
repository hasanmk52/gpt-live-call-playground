-- The backend (tool) model no longer receives the Customer info section by default, so the tool parameter text
-- must not point at it. Only the original seeded wording is replaced; edited descriptions are left alone.
UPDATE backend_tool
SET parameters_schema = replace(parameters_schema::text,
        'It is in the customer info you were given.',
        'Use the account number already known for this call; only ask the customer if it is not known.')::jsonb
WHERE technical_name = 'check_account_balance';
