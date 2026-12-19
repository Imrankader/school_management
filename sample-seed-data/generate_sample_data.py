"""Builds the sample upload files for the School Management app.  python generate_sample_data.py
Output (next to this script):
  01_Students_Upload.xlsx   -> Students > Bulk Upload                 (importer reads the FIRST sheet only)
  02_Fees_Upload.xlsx       -> Billing  > Bulk Upload                 (needs the students from file 01 first)
  03_Marks_Upload.xlsx      -> Marks    > Bulk Upload, exam "Quarterly" (needs file 01 first)
  00_README_and_manual_entry_data.xlsx -> instructions + suggested content for pages that have no bulk upload
All people are fictional; admission numbers are DEMO001... so they are easy to spot and delete.
Deterministic: running it twice produces identical files."""
import pathlib, random
from openpyxl import Workbook
from openpyxl.styles import Alignment, Font, PatternFill
from openpyxl.utils import get_column_letter

OUT = pathlib.Path(__file__).parent
HEAD_FILL = PatternFill("solid", fgColor="1F2A5C")
HEAD_FONT = Font(bold=True, color="FFFFFF")
rnd = random.Random(2026)

CLASSES = ["LKG", "UKG", "Class I", "Class II", "Class III", "Class IV", "Class V", "Class VI", "Class VII", "Class VIII"]
FIRST_M = ["Arjun", "Karthik", "Vishnu", "Rohan", "Surya", "Dinesh", "Pranav", "Harish", "Naveen", "Bharath", "Ganesh", "Lokesh", "Yuvan", "Siddharth", "Mohan"]
FIRST_F = ["Ananya", "Divya", "Harini", "Keerthana", "Meera", "Nandhini", "Priya", "Sanjana", "Tharini", "Varsha", "Janani", "Kavya", "Lakshmi", "Pooja", "Revathi"]
SURNAMES = ["Raman", "Kumar", "Selvam", "Murugan", "Krishnan", "Subramani", "Natarajan", "Venkatesh", "Palani", "Ravi"]
MOTHERS = ["Lakshmi", "Meenakshi", "Revathi", "Sudha", "Kalpana", "Geetha", "Uma", "Saranya", "Vasanthi", "Malathi"]
BLOOD = ["A+", "B+", "O+", "AB+", "A-", "B-", "O-", "AB-"]

students = []
n = 0
for ci, cls in enumerate(CLASSES):
    for k in range(3):
        n += 1
        female = (n % 2 == 0)
        first = (FIRST_F if female else FIRST_M)[(n * 7) % 15]
        sur = SURNAMES[(n * 3) % 10]
        father = f"{FIRST_M[(n * 5) % 15]} {sur}"
        year = 2026 - (3 + ci) - 1
        students.append(dict(
            no=n, adm=f"DEMO{n:03d}", name=f"{first} {sur}", cls=cls, section="AB"[k % 2], dob=f"{(n % 27) + 1:02d}-{(n % 12) + 1:02d}-{year}",
            gender="Female" if female else "Male", father=father, mother=f"{MOTHERS[(n * 3) % 10]} {sur}",
            fmob=f"98765{n:05d}", mmob=f"98766{n:05d}", addr=f"{n}, Sample Street, Sample Town - 600001",
            blood=BLOOD[n % 8], joined=f"01-06-{min(year + 3 + ci, 2026)}", ci=ci))


def style(ws, widths):
    for c in ws[1]:
        c.fill, c.font = HEAD_FILL, HEAD_FONT
        c.alignment = Alignment(horizontal="center", vertical="center", wrap_text=True)
    for i, w in enumerate(widths, 1):
        ws.column_dimensions[get_column_letter(i)].width = w
    ws.freeze_panes = "A2"


# ---------------------------------------------------------------- 01 students
wb = Workbook(); ws = wb.active; ws.title = "Students"
heads = ["S.No", "Adm No", "Name", "Class", "Section", "DOB", "Gender", "Father Name", "Mother Name", "Guardian Name",
         "Father Mobile Number", "Mother Mobile Number", "Guardian Mobile Number", "Address", "Blood Group", "Joining Date"]
ws.append(heads)
for s in students:
    ws.append([s["no"], s["adm"], s["name"], s["cls"], s["section"], s["dob"], s["gender"], s["father"], s["mother"], "",
               s["fmob"], s["mmob"], "", s["addr"], s["blood"], s["joined"]])
for row in ws.iter_rows(min_row=2):
    for c in row:
        c.number_format = "@"          # text: keeps dd-MM-yyyy and phone numbers exactly as typed
style(ws, [6, 10, 20, 11, 9, 12, 9, 20, 20, 16, 18, 18, 18, 36, 11, 13])
wb.save(OUT / "01_Students_Upload.xlsx")

# ---------------------------------------------------------------- 02 fees
ROMAN = {"I": 1, "II": 2, "III": 3, "IV": 4, "V": 5, "VI": 6, "VII": 7, "VIII": 8, "IX": 9, "X": 10, "XI": 11, "XII": 12}


def stored_class(cls):
    """The Students importer accepts 'Class I' but the app STORES 'Class 1'; the Fees importer compares with the stored form
    (it is what the app's own Fees template writes), so this file must use 'Class 1', 'Class 2', ..."""
    if cls.startswith("Class ") and cls[6:] in ROMAN:
        return f"Class {ROMAN[cls[6:]]}"
    return cls


wb = Workbook(); ws = wb.active; ws.title = "Fees"
ws.append(["S.No", "Student Name", "Adm No", "Class", "Section", "Term Fees - 1", "Term Fees - 2", "Term Fees - 3", "Bus Fees", "Exam Fees", "Paid Amount"])
for s in students:
    ci = s["ci"]
    t1, t2, t3 = 8000 + 1500 * ci, 6000 + 1000 * ci, 5000 + 800 * ci
    bus = 4500 if s["no"] % 3 == 0 else 0
    exam = 1200
    paid = [0, t1, t1 + t2 // 2, t1 + t2 + t3 + bus + exam][s["no"] % 4]   # unpaid / term-1 / part-paid / fully paid
    ws.append([s["no"], s["name"], s["adm"], stored_class(s["cls"]), s["section"], t1, t2, t3, bus, exam, paid])
style(ws, [6, 22, 10, 11, 9, 14, 14, 14, 11, 11, 13])
wb.save(OUT / "02_Fees_Upload.xlsx")

# ---------------------------------------------------------------- 03 marks
SUBJECTS = ["Tamil", "English", "Mathematics", "Science", "Social Science"]
wb = Workbook(); ws = wb.active; ws.title = "Marks"
ws.append(["S.No", "Mobile", "Name", "Class"] + SUBJECTS + ["Total", "Average", "Grade"] + [f"A {x}" for x in SUBJECTS])
first, last = 5, 5 + len(SUBJECTS) - 1                      # E..I
rowno = 1
for s in [x for x in students if 2 <= x["ci"] <= 6]:        # Class I .. Class V
    rowno += 1
    marks = [rnd.randint(38, 97) for _ in SUBJECTS]
    absent = {3} if s["no"] == 9 else set()                   # one student absent in Science (index 3)
    cells = [None if i in absent else m for i, m in enumerate(marks)]
    rng = f"{get_column_letter(first)}{rowno}:{get_column_letter(last)}{rowno}"
    ws.append([rowno - 1, s["fmob"], s["name"], s["cls"]] + cells +
              [f'=IF(COUNT({rng})=0,"",SUM({rng}))', f'=IF(COUNT({rng})=0,"",ROUND(AVERAGE({rng}),1))',
               f'=IF(COUNT({rng})=0,"",IF(J{rowno}/{len(SUBJECTS)}>=90,"A+",IF(J{rowno}/{len(SUBJECTS)}>=80,"A",IF(J{rowno}/{len(SUBJECTS)}>=70,"B+",IF(J{rowno}/{len(SUBJECTS)}>=60,"B",IF(J{rowno}/{len(SUBJECTS)}>=50,"C","D"))))))']
              + ["A" if i in absent else None for i in range(len(SUBJECTS))])
for r in ws.iter_rows(min_row=2, min_col=2, max_col=2):
    r[0].number_format = "@"
style(ws, [6, 14, 20, 11] + [11] * 5 + [8, 9, 7] + [12] * 5)
wb.save(OUT / "03_Marks_Upload.xlsx")

# ---------------------------------------------------------------- 00 readme + manual data
wb = Workbook(); ws = wb.active; ws.title = "READ ME"
lines = [
    ("SAMPLE SEED DATA FOR THE SCHOOL MANAGEMENT APP", True),
    ("All names, phone numbers and amounts are made up. Admission numbers are DEMO001 to DEMO030 so they are easy to find and remove.", False),
    ("", False),
    ("READ THIS BEFORE UPLOADING ANYTHING TO THE LIVE SCHOOL", True),
    ("The live school holds real customer data. Uploading these files puts 30 fictional students (and their fees and marks) into that same school's lists, reports and totals.", False),
    ("Students are matched by Admission No: a row with an admission number that already exists UPDATES that real student instead of adding a new one. DEMO numbers avoid this, but never change them to real admission numbers.", False),
    ("Safest use: (a) use these files only as a format guide and fill your own real data in the same columns, or (b) upload them to a separate demo/test school, not the live one.", False),
    ("", False),
    ("UPLOAD ORDER (each importer reads only the FIRST sheet of its file)", True),
    ("1. 01_Students_Upload.xlsx  -> Admin > Students > Bulk Upload (choose All Classes).", False),
    ("2. 02_Fees_Upload.xlsx      -> Admin > Billing > Bulk Upload. Students must exist first (matched by Adm No).", False),
    ("3. 03_Marks_Upload.xlsx     -> Admin > Marks > Bulk Upload, choose the exam 'Quarterly'. Subjects must exist (Tamil, English, Mathematics, Science, Social Science are in the standard list). Marks must be between 0 and the exam's maximum (sample marks are 38 to 97, so the exam maximum must be 100).", False),
    ("", False),
    ("RULES THE IMPORTERS ENFORCE", True),
    ("Students: Adm No, Name and Class are required. At least one of Father / Mother / Guardian name is required for a new student. Mobile numbers must be 10 digits starting 6 to 9. Dates must be dd-MM-yyyy (e.g. 15-08-2021). Gender: Male, Female or Other. Blood group: A+, A-, B+, B-, AB+, AB-, O+, O-.", False),
    ("Fees: the student must already exist; amounts are plain non-negative numbers; Paid Amount is what has already been collected. The Class column must be written exactly as the app stores it: LKG, UKG, Class 1, Class 2 ... (numbers, not Roman numerals, unlike the Students file). Easiest and safest for real data: download the Fees template from the Billing page and paste your amounts into it.", False),
    ("Marks: column names must match the subject names exactly. Type A in the 'A <subject>' column (and leave the mark empty) for an absent student. Total, Average and Grade are formulas and are ignored on upload.", False),
    ("Optional student columns (not in the sample, to avoid creating logins with a shared password): 'Parent Login Phone Number' and 'Parent Login Password'.", False),
    ("", False),
    ("The tabs after this one are suggested content for pages that have NO bulk upload; type them into the app by hand.", False),
]
for text, bold in lines:
    ws.append([text]); ws.cell(ws.max_row, 1).font = Font(bold=bold, size=12 if bold else 11)
    ws.cell(ws.max_row, 1).alignment = Alignment(wrap_text=True, vertical="top")
ws.column_dimensions["A"].width = 130


def sheet(title, header, rows, widths):
    s = wb.create_sheet(title); s.append(header)
    for r in rows:
        s.append(r)
    style(s, widths)


sheet("Staff accounts (manual)", ["Name", "Role", "Email (fictional)", "Notes"],
      [["Sample Teacher One", "TEACHER", "teacher.one@demo.example", "Assign classes in the app; set a password yourself"],
       ["Sample Teacher Two", "TEACHER", "teacher.two@demo.example", ""],
       ["Sample Admin", "ADMIN", "admin.demo@demo.example", "Only create if you need a second admin"]], [24, 12, 30, 50])
sheet("Holidays (manual)", ["Date", "Holiday name", "Type"],
      [["2026-12-25", "Christmas", "Public holiday"], ["2027-01-14", "Pongal", "Public holiday"], ["2027-01-26", "Republic Day", "Public holiday"],
       ["2026-12-20", "Winter break begins", "School holiday"]], [14, 26, 18])
sheet("Homework (manual)", ["Class / Section", "Subject", "Title", "Description", "Due date"],
      [["Class III / A", "Mathematics", "Multiplication tables 6 to 9", "Write each table twice in the notebook", "2026-11-20"],
       ["Class V / B", "Science", "Parts of a plant", "Draw and label a plant", "2026-11-21"],
       ["LKG / A", "English", "Letters A to E", "Practise writing in the line book", "2026-11-19"]], [16, 14, 30, 44, 12])
sheet("Notices (manual)", ["Title", "Message", "Audience"],
      [["Parent-teacher meeting", "Meeting on Saturday 5 Dec, 10 am to 1 pm. Please attend.", "Parents"],
       ["Quarterly exam timetable", "The timetable is available in the Daily Schedule page.", "Parents and teachers"]], [28, 70, 22])
sheet("Leave reasons (manual)", ["Reason"], [["Fever / illness"], ["Family function"], ["Out of station"], ["Medical appointment"]], [30])
sheet("Vacancies (manual)", ["Position", "Subject / area", "Experience", "Description"],
      [["Primary teacher", "All subjects", "1+ years", "Sample vacancy entry for testing the Vacancies page"]], [22, 18, 14, 60])
wb.save(OUT / "00_README_and_manual_entry_data.xlsx")
print("written:", ", ".join(sorted(p.name for p in OUT.glob("*.xlsx"))))
