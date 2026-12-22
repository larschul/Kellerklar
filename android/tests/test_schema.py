# SPDX-License-Identifier: AGPL-3.0-only
"""Run the actual schema statements in desktop SQLite; not an Android runtime test."""
import pathlib
import re
import sqlite3

source = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/java/ch/kellerklar/local/CellarDb.java"
db = sqlite3.connect(":memory:")
statements = re.findall(r'db.execSQL\("([^"]+)"\)', source.read_text())
for statement in statements:
    if statement.startswith("CREATE "):
        db.execute(statement)

# Run the exact migration statements against a version-1 database with existing content.
old = sqlite3.connect(":memory:")
new_create = statements[0]
legacy_create = re.sub(r", (country|region|grapes|wineType) TEXT NOT NULL DEFAULT ''", "", new_create)
old.execute(legacy_create)
old.execute(statements[1])
old.execute("INSERT INTO bottles(producer,name,rack,slot,rackKey,slotKey,notes,photo) VALUES('Domaine','Historic','A','01','a','01','note',?)", (b"photo",))
for statement in statements:
    if statement.startswith("ALTER TABLE"):
        old.execute(statement)
assert old.execute("SELECT name,notes,photo,country,region,grapes,wineType FROM bottles").fetchone() == ("Historic","note",b"photo","","","","")
old.execute("UPDATE bottles SET country='France', region='Burgund', grapes='Pinot Noir', wineType='Rotwein'")
assert old.execute("SELECT country,region,grapes,wineType FROM bottles").fetchone() == ("France","Burgund","Pinot Noir","Rotwein")
print("SQLite: non-destructive v1 → v2 migration and new fields passed.")


def add(rack, slot, consumed=0):
    db.execute(
        "INSERT INTO bottles(producer,name,rack,slot,rackKey,slotKey,notes,consumed) VALUES(?,?,?,?,?,?,?,?)",
        ("", "Wine", rack, slot, rack.strip().lower(), slot.strip().lower(), "", consumed),
    )


add("A", "1")
try:
    add("a", "1")
    raise AssertionError("Duplicate active slot accepted")
except sqlite3.IntegrityError:
    pass
db.execute("UPDATE bottles SET consumed=1")
add("a", "1")
add("", "")
add("", "")
db.commit()
try:
    with db:
        db.execute("DELETE FROM bottles")
        add("x", "2")
        add("X", "2")
except sqlite3.IntegrityError:
    pass
assert db.execute("SELECT count(*) FROM bottles").fetchone()[0] == 4
print("SQLite: slot uniqueness, slot release, empty locations and transactional rollback passed.")


# Entire group insertion rolls back if a later slot is already occupied.
try:
    with db:
        add("A", "2")
        add("a", "1")
except sqlite3.IntegrityError:
    pass
assert db.execute("SELECT count(*) FROM bottles WHERE rackKey='a' AND slotKey='2'").fetchone()[0] == 0
print("SQLite: group insert rolls back on collision.")

