-- To find the clicks past the retention period without reading the whole table.
CREATE INDEX clicks_clicked_at_idx ON clicks (clicked_at);
