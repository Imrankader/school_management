// "Filter Subject" value for the Total option. "Total" is worked out on the page (the sum of each
// student's subject marks for an exam), never stored as a subject, so it can't be double-counted in averages
// or show up as a subject elsewhere.
// Shared by the admin Marks View and the Parent portal.
export const TOTAL_SUBJECT = '__TOTAL__';

// Same cut-offs as the Marks page's grade column.
const gradeFor = (score, max) => {
  const pct = (score / max) * 100;
  if (pct >= 90) return 'A+';
  if (pct >= 80) return 'A';
  if (pct >= 70) return 'B+';
  if (pct >= 60) return 'B';
  if (pct >= 50) return 'C';
  if (pct >= 35) return 'D';
  return 'F';
};

// Folds one-row-per-subject mark records into one Total row per student and exam.
export const buildTotalRows = (marks) => {
  const byStudentExam = new Map();
  marks.forEach((m) => {
    const key = `${m.studentId}|${m.examId ?? m.examName}`;
    let t = byStudentExam.get(key);
    if (!t) {
      t = {
        id: `total-${key}`,
        isTotal: true,
        studentId: m.studentId,
        admissionNumber: m.admissionNumber,
        studentName: m.studentName,
        className: m.className,
        section: m.section,
        examName: m.examName,
        subjectName: 'Total',
        marksObtained: 0,
        maxMarks: 0,
        subjectCount: 0,
        absentCount: 0,
      };
      byStudentExam.set(key, t);
    }
    t.marksObtained += Number(m.marksObtained || 0);
    t.maxMarks += Number(m.maxMarks || 100);
    t.subjectCount += 1;
    if (m.grade === 'AB') t.absentCount += 1;
  });
  const round2 = (n) => Math.round(n * 100) / 100;
  return [...byStudentExam.values()].map((t) => ({
    ...t,
    marksObtained: round2(t.marksObtained),
    maxMarks: round2(t.maxMarks),
    grade: gradeFor(t.marksObtained, t.maxMarks),
  }));
};

// A stored subject literally named "Total" is a summary too, not a subject.
export const isTotalSubject = (m) => (m.subjectName || '').trim().toLowerCase() === 'total';
