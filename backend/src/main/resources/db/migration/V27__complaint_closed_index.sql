-- F-012 F13 (AC-7.2, AC-7.4): "closed in a period", by the closing moment
CREATE INDEX ix_complaint_closed ON complaint (society_id, closed_at) WHERE status = 'CLOSED';
