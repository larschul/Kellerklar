# SPDX-License-Identifier: AGPL-3.0-only
"""Exercise actual schema and migration SQL with desktop SQLite (not an Android runtime test)."""
import pathlib
import re
import sqlite3

source = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/java/ch/kellerklar/local/CellarDb.java"
statements = re.findall(r'db.execSQL\("([^"]+)"\)', source.read_text())
creation = [x for x in statements if x.startswith("CREATE ")]
migration = [x for x in statements if x.startswith("ALTER TABLE")]
drop = next(x for x in statements if x.startswith("DROP INDEX"))
db = sqlite3.connect(":memory:")
for statement in creation:
    db.execute(statement)

def add(conn, rack, slot, consumed=0, shared=0, vintage=None, name="Wine"):
    return conn.execute(
        "INSERT INTO bottles(producer,name,rack,slot,rackKey,slotKey,notes,consumed,sharedSlot,vintage) VALUES(?,?,?,?,?,?,?,?,?,?)",
        ("", name, rack, slot, rack.strip().lower(), slot.strip().lower(), "", consumed, shared, vintage),
    ).lastrowid

def rejected(fn):
    try:
        fn()
    except sqlite3.IntegrityError:
        return
    raise AssertionError("Location conflict accepted")

# Migration from each previous schema; preserve original metadata, image, and occupied slot.
for version in (1,2):
    old = sqlite3.connect(":memory:")
    legacy_create = re.sub(r", sharedSlot INTEGER NOT NULL DEFAULT 0 CHECK\(sharedSlot IN \(0,1\)\)", "", creation[0])
    if version == 1:
        legacy_create = re.sub(r", (country|region|grapes|wineType) TEXT NOT NULL DEFAULT ''", "", legacy_create)
    old.execute(legacy_create)
    old.execute("CREATE UNIQUE INDEX unique_active_slot ON bottles(rackKey,slotKey) WHERE consumed=0 AND rackKey<>'' AND slotKey<>''")
    old.execute("INSERT INTO bottles(producer,name,rack,slot,rackKey,slotKey,notes,photo) VALUES('Domaine','Historic','A','01','a','01','note',?)", (b"photo",))
    if version==2:
        old.execute("UPDATE bottles SET country='France',region='Burgund',grapes='Pinot Noir',wineType='Rotwein'")
    for statement in migration:
        if version==1 or " sharedSlot " in statement:
            old.execute(statement)
    old.execute(drop)
    for statement in creation[1:]:
        old.execute(statement)
    expected=("France","Burgund","Pinot Noir","Rotwein") if version==2 else ("","","","")
    assert old.execute("SELECT name,notes,photo,sharedSlot,country,region,grapes,wineType FROM bottles").fetchone() == ("Historic","note",b"photo",0,*expected)
    rejected(lambda:add(old,"a","01",shared=1))
    old.execute("UPDATE bottles SET consumed=1")
    add(old,"a","01",shared=1)
    add(old,"A","01",shared=1)
print("SQLite: v1/v2 migration, legacy fields, photos and slot rules preserved.")

# Single positions remain unique; consumed records release a position.
a=add(db,"A","1")
rejected(lambda:add(db,"a","1"))
db.execute("UPDATE bottles SET consumed=1 WHERE id=?",(a,))
add(db,"a","1")
add(db,"","")
add(db,"","")
db.commit()
# Full multi-bottle insertion rolls back if a later slot is already occupied.
try:
    with db:
        add(db,"A","2")
        add(db,"a","1")
except sqlite3.IntegrityError:
    pass
assert db.execute("SELECT count(*) FROM bottles WHERE rackKey='a' AND slotKey='2'").fetchone()[0]==0

# Multiple vintage groups and distinct wines can occupy the same large compartment.
x=add(db,"B","Box",shared=1,vintage=2018)
y=add(db,"b","box",shared=1,vintage=2018)
z=add(db,"B","BOX",shared=1,vintage=2020)
add(db,"B","Box",shared=1,vintage=2021,name="Other wine")
rejected(lambda:add(db,"B","box"))
rejected(lambda:add(db,"A","1",shared=1))
rejected(lambda:db.execute("UPDATE bottles SET sharedSlot=0 WHERE id=?",(x,)))
db.execute("UPDATE bottles SET consumed=1 WHERE id=?",(x,))
assert db.execute("SELECT vintage,count(*) FROM bottles WHERE rackKey='b' AND slotKey='box' AND consumed=0 GROUP BY vintage ORDER BY vintage").fetchall()==[(2018,1),(2020,1),(2021,1)]
# Moving a bottle into another occupied compartment with mixed location types fails.
rejected(lambda:db.execute("UPDATE bottles SET rack='A',slot='1',rackKey='a',slotKey='1' WHERE id=?",(z,)))
db.commit()
before=db.execute("SELECT count(*) FROM bottles").fetchone()[0]
try:
    with db:
        add(db,"B","box",shared=1,vintage=2022)
        add(db,"B","box",shared=0,vintage=2022)
except sqlite3.IntegrityError:
    pass
assert db.execute("SELECT count(*) FROM bottles").fetchone()[0]==before
print("SQLite: shared bins, mixed vintages/wines, conflict guards, individual consumption and rollback passed.")
