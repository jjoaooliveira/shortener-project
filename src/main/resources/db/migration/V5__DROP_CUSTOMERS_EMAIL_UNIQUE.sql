-- Customers are identified by the token subject, and a recreated account repeats the email.
-- Name PostgreSQL gave to the UNIQUE constraint of customers.email in V1.
ALTER TABLE customers DROP CONSTRAINT customers_email_key;
