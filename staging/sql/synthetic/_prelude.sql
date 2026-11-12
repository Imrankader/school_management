-- Shared by every seed_<module>.sql (the orchestrator prepends it inside the same transaction).
-- Everything is a pure function of the id: no randomness, no real values. The same student id means the same
-- student in all six databases. 120 students: ids 1-80 belong to school 1, 81-120 to school 2.
CREATE TEMP TABLE _cls(idx int, name text) ON COMMIT DROP;
INSERT INTO _cls VALUES (1,'LKG'),(2,'UKG'),(3,'Class 1'),(4,'Class 2'),(5,'Class 3'),(6,'Class 4'),(7,'Class 5'),(8,'Class 10');

CREATE TEMP TABLE _stu ON COMMIT DROP AS
SELECT g                                                   AS id,
       'SYN' || lpad(g::text, 4, '0')                      AS admission_number,
       'Synthetic Student ' || lpad(g::text, 3, '0')       AS name,
       c.name                                              AS class_name,
       c.idx                                               AS class_idx,
       CASE WHEN g % 2 = 1 THEN 'A' ELSE 'B' END           AS section,
       CASE WHEN g <= 80 THEN 1 ELSE 2 END                 AS school_id
  FROM generate_series(1, 120) g
  JOIN _cls c ON c.idx = 1 + ((g - 1) % 8);
