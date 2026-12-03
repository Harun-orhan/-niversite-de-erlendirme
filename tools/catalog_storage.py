from __future__ import annotations

import hashlib
import json
import os
import re
import shutil
import time
import unicodedata
from collections import defaultdict
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
CATALOG_ROOT = ASSETS / "course_catalog"
GLOBAL_INDEX = CATALOG_ROOT / "index.json"
LEGACY_FILE = ASSETS / "course_catalog.json"
BACKUP_FILE = ROOT / "tools/catalog_backup/course_catalog_legacy.json"
UNIVERSITIES_FILE = ASSETS / "yok_universities.json"


def normalize(value: str) -> str:
    value = value.lower().replace("ı", "i")
    value = "".join(
        char for char in unicodedata.normalize("NFKD", value)
        if not unicodedata.combining(char)
    )
    return re.sub(r"[^a-z0-9]+", " ", value).strip()


def read_json(path: Path, default):
    if not path.exists():
        return default
    return json.loads(path.read_text(encoding="utf-8"))


def write_json(path: Path, value, pretty: bool = False) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = path.with_suffix(path.suffix + ".tmp")
    text = json.dumps(
        value,
        ensure_ascii=False,
        indent=2 if pretty else None,
        separators=None if pretty else (",", ":"),
    ) + "\n"
    temporary.write_text(text, encoding="utf-8")
    last_error: OSError | None = None
    for attempt in range(5):
        try:
            os.replace(temporary, path)
            return
        except OSError as error:
            last_error = error
            time.sleep(0.25 * (attempt + 1))
    raise RuntimeError(f"Dosya güncellenemedi: {path}: {last_error}")


def stable_file_name(value: str) -> str:
    return hashlib.sha256(normalize(value).encode("utf-8")).hexdigest()[:16] + ".json"


def yok_ids() -> dict[str, int]:
    return {
        normalize(item["name"]): int(item["yokId"])
        for item in read_json(UNIVERSITIES_FILE, [])
    }


def university_folder(university: str) -> str:
    found = yok_ids().get(normalize(university))
    if found:
        return str(found)
    return "u_" + hashlib.sha256(normalize(university).encode("utf-8")).hexdigest()[:12]


def university_index_path(folder: str) -> Path:
    return CATALOG_ROOT / folder / "index.json"


def department_path(folder: str, file_name: str) -> Path:
    return CATALOG_ROOT / folder / "departments" / file_name


def payload_for(university: str, department: str, courses: list[dict], source_name: str) -> dict:
    classes: dict[str, dict[str, list[list[str]]]] = {}
    seen: set[tuple] = set()
    for course in courses:
        semester = int(course["semester"])
        if semester not in range(1, 13):
            continue
        code = str(course.get("code", "")).strip()
        title = str(course.get("title", "")).strip()
        instructor = str(course.get("instructor", "")).strip()
        if not title:
            continue
        key = (semester, code, title, instructor)
        if key in seen:
            continue
        seen.add(key)
        year = str((semester + 1) // 2)
        term = "fall" if semester % 2 == 1 else "spring"
        entry = [code, title]
        if instructor:
            entry.append(instructor)
        classes.setdefault(year, {"fall": [], "spring": []})[term].append(entry)
    for terms in classes.values():
        terms["fall"].sort(key=lambda item: (item[0], item[1]))
        terms["spring"].sort(key=lambda item: (item[0], item[1]))
    return {
        "university": university,
        "department": department,
        "sourceName": source_name,
        "classes": classes,
    }


def write_department(university: str, department: str, courses: list[dict], source_name: str) -> int:
    global_index = read_json(GLOBAL_INDEX, {"version": 1, "universities": {}})
    university_key = normalize(university)
    folder = global_index["universities"].get(university_key, {}).get("folder") or university_folder(university)
    university_index_file = university_index_path(folder)
    university_index = read_json(
        university_index_file,
        {"university": university, "departments": {}},
    )
    department_key = normalize(department)
    file_name = university_index["departments"].get(department_key, {}).get("file") or stable_file_name(department)
    payload = payload_for(university, department, courses, source_name)
    write_json(department_path(folder, file_name), payload)
    university_index["university"] = university
    university_index["departments"][department_key] = {"name": department, "file": file_name}
    write_json(university_index_file, university_index)
    global_index["universities"][university_key] = {"name": university, "folder": folder}
    write_json(GLOBAL_INDEX, global_index)
    return sum(
        len(terms[term])
        for terms in payload["classes"].values()
        for term in ("fall", "spring")
    )


def completed_departments() -> set[tuple[str, str]]:
    global_index = read_json(GLOBAL_INDEX, {"universities": {}})
    result: set[tuple[str, str]] = set()
    for university_key, entry in global_index.get("universities", {}).items():
        university_index = read_json(university_index_path(entry["folder"]), {"departments": {}})
        for department_key in university_index.get("departments", {}):
            result.add((university_key, department_key))
    return result


def migrate_legacy() -> dict:
    if not LEGACY_FILE.exists():
        return {"migrated": False, "reason": "legacy_missing"}
    if GLOBAL_INDEX.exists():
        return {"migrated": False, "reason": "split_exists"}

    rows = read_json(LEGACY_FILE, [])
    grouped: dict[tuple[str, str], list[dict]] = defaultdict(list)
    names: dict[tuple[str, str], tuple[str, str, str]] = {}
    for row in rows:
        key = (normalize(row["university"]), normalize(row["department"]))
        grouped[key].append(row)
        names[key] = (
            row["university"],
            row["department"],
            row.get("sourceName") or f'{row["university"]} Bilgi Paketi',
        )

    for index, (key, course_rows) in enumerate(grouped.items(), start=1):
        university, department, source_name = names[key]
        write_department(university, department, course_rows, source_name)
        if index % 25 == 0 or index == len(grouped):
            print(f"MIGRATED {index}/{len(grouped)} departments", flush=True)

    BACKUP_FILE.parent.mkdir(parents=True, exist_ok=True)
    shutil.move(str(LEGACY_FILE), str(BACKUP_FILE))
    return {
        "migrated": True,
        "rows": len(rows),
        "departments": len(grouped),
        "backup": str(BACKUP_FILE),
    }
