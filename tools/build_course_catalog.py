#!/usr/bin/env python3
"""Build the offline course catalog without replacing existing records.

The script understands the public Proliz Bologna pages used by many Turkish
universities. It checkpoints after every program, so an interrupted run can be
continued safely with the same command.
"""

from __future__ import annotations

import argparse
import html
import http.client
import re
import ssl
import time
import urllib.request

from catalog_storage import (
    ROOT,
    completed_departments,
    migrate_legacy,
    normalize,
    write_department,
)


SERVICE_FILE = ROOT / "app/src/main/java/com/harun/universite_degerlendirme/OfficialCourseCatalogService.kt"
PROGRAM_RE = re.compile(
    r'<a\b[^>]*href=["\']([^"\']*curOp=showPac[^"\']*)["\'][^>]*>(.*?)</a>',
    re.I | re.S,
)
ROW_RE = re.compile(r"<tr\b[^>]*>(.*?)</tr>", re.I | re.S)
CELL_RE = re.compile(r"<td\b[^>]*>(.*?)</td>", re.I | re.S)
TAG_RE = re.compile(r"<[^>]+>")
SEMESTER_RE = re.compile(r"(\d+)\s*\.?\s*Yarıyıl\s+Ders\s+Planı", re.I)
CLASS_YEAR_RE = re.compile(r"(\d+)\s*\.?\s*(?:Sınıf|Yıl)\s+Ders\s+Planı", re.I)
MAP_RE = re.compile(r'^\s*"([^"]+ Üniversite(?:si|ler))" to "(https://[^"]+/oibs/bologna)"', re.M)
SSL_CONTEXT: ssl.SSLContext | None = None
LONG_PROGRAM_MARKERS = ("tip", "dis hekimligi", "eczacilik", "veteriner")


def clean(value: str) -> str:
    value = TAG_RE.sub(" ", value)
    return re.sub(r"\s+", " ", html.unescape(value).replace("\xa0", " ")).strip()


def canonical_department(value: str) -> str:
    # Search exposes the base YÖK department name; language/second-education
    # variants are catalog details and should not create fake departments.
    value = re.sub(r"\s*\([^)]*(?:İngilizce|İÖ|Uzaktan|UOLP|%\s*\d+)[^)]*\)\s*$", "", value, flags=re.I)
    return clean(value)


def fetch(url: str, attempts: int = 3) -> str:
    request = urllib.request.Request(
        url,
        headers={
            "User-Agent": "PusulAkademiCatalogBuilder/1.0",
            "Accept": "text/html,application/xhtml+xml",
        },
    )
    last_error: Exception | None = None
    for attempt in range(attempts):
        try:
            with urllib.request.urlopen(request, timeout=60, context=SSL_CONTEXT) as response:
                encoding = response.headers.get_content_charset() or "utf-8"
                try:
                    payload = response.read()
                except http.client.IncompleteRead as error:
                    # Some university servers close large HTML responses a few
                    # bytes early. The missing tail is normally only footer
                    # markup; keep the complete course rows already received.
                    payload = error.partial
                    print(
                        f"WARNING partial response accepted for {url}: "
                        f"{len(payload)} bytes received",
                        flush=True,
                    )
                return payload.decode(encoding, errors="replace")
        except Exception as error:  # network failures are checkpoint-safe
            last_error = error
            time.sleep(1.5 * (attempt + 1))
    raise RuntimeError(f"{url}: {last_error}")


def mappings() -> list[tuple[str, str]]:
    source = SERVICE_FILE.read_text(encoding="utf-8")
    return [(name, url.rstrip("/")) for name, url in MAP_RE.findall(source)]


def programs(base: str) -> list[tuple[str, str]]:
    page = fetch(f"{base}/unitSelection.aspx?type=lis&lang=tr")
    result: list[tuple[str, str]] = []
    seen: set[tuple[str, str]] = set()
    for href, raw_name in PROGRAM_RE.findall(page):
        name = canonical_department(raw_name)
        match = re.search(r"(?:[?&]|&amp;)curSunit=(\d+)", href, re.I)
        if not match or not name:
            continue
        item = (name, match.group(1))
        if item not in seen:
            result.append(item)
            seen.add(item)
    return result


def courses(base: str, program_id: str) -> list[dict]:
    page = fetch(f"{base}/progCourses.aspx?lang=tr&curSunit={program_id}")
    semester = 0
    output: list[dict] = []
    for raw_row in ROW_RE.findall(page):
        cells = [clean(cell) for cell in CELL_RE.findall(raw_row)]
        cells = [cell for cell in cells if cell]
        if not cells:
            continue
        heading = SEMESTER_RE.search(" ".join(cells))
        if heading:
            semester = int(heading.group(1))
            continue
        class_heading = CLASS_YEAR_RE.search(" ".join(cells))
        if class_heading:
            # Some medicine/dentistry catalogs publish one annual table instead
            # of separate fall/spring tables. Store it under that class's fall
            # term so it remains visible without duplicating every course.
            semester = int(class_heading.group(1)) * 2 - 1
            continue
        if semester not in range(1, 13) or len(cells) < 2:
            continue
        code, title = cells[0], cells[1]
        if "ders kodu" in normalize(code) or "toplam akts" in normalize(code):
            continue
        output.append({"semester": semester, "code": code, "title": title})
    unique: dict[tuple, dict] = {}
    for row in output:
        unique[(row["semester"], row["code"], row["title"])] = row
    return list(unique.values())


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--max-programs", type=int, default=50)
    parser.add_argument("--university", help="Only process university names containing this text")
    parser.add_argument("--start-at", help="Skip universities before this exact university name")
    parser.add_argument("--delay", type=float, default=0.35)
    parser.add_argument(
        "--insecure",
        action="store_true",
        help="Disable HTTPS certificate verification for sites with a broken certificate chain",
    )
    parser.add_argument(
        "--refresh-long-programs",
        action="store_true",
        help="Re-download existing medicine, dentistry, pharmacy and veterinary programs",
    )
    args = parser.parse_args()

    global SSL_CONTEXT
    if args.insecure:
        SSL_CONTEXT = ssl._create_unverified_context()
        print("WARNING HTTPS certificate verification is disabled for this run", flush=True)

    migration = migrate_legacy()
    if migration.get("migrated"):
        print(
            f'MIGRATION complete: {migration["departments"]} departments, '
            f'{migration["rows"]} courses',
            flush=True,
        )
    completed = completed_departments()
    processed = 0
    errors = 0
    start_reached = args.start_at is None
    for university, base in mappings():
        if not start_reached:
            if normalize(university) == normalize(args.start_at):
                start_reached = True
            else:
                continue
        if args.university and normalize(args.university) not in normalize(university):
            continue
        try:
            university_programs = programs(base)
            print(f"UNIVERSITY {university}: {len(university_programs)} programs", flush=True)
        except Exception as error:
            errors += 1
            print(f"ERROR {university}: {error}", flush=True)
            continue
        for department, program_id in university_programs:
            department_key = (normalize(university), normalize(department))
            is_long_program = any(
                marker in normalize(department)
                for marker in LONG_PROGRAM_MARKERS
            )
            if department_key in completed and not (
                args.refresh_long_programs and is_long_program
            ):
                continue
            if processed >= args.max_programs:
                print(f"LIMIT reached: added={processed}, errors={errors}", flush=True)
                return
            try:
                program_courses = courses(base, program_id)
                if program_courses:
                    stored = write_department(
                        university,
                        department,
                        program_courses,
                        f"{university} Bilgi Paketi",
                    )
                    processed += 1
                    completed.add(department_key)
                    print(f"ADDED {university} / {department}: {stored} courses", flush=True)
                else:
                    print(f"EMPTY {university} / {department}: no standard 1-12 semester courses", flush=True)
            except Exception as error:
                errors += 1
                print(f"ERROR {university} / {department}: {error}", flush=True)
            time.sleep(args.delay)
    if args.start_at and not start_reached:
        print(
            f'ERROR start university not found in supported catalog sources: "{args.start_at}".',
            flush=True,
        )
        raise SystemExit(2)
    print(f"DONE added={processed}, errors={errors}", flush=True)


if __name__ == "__main__":
    main()
