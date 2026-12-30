# SPDX-License-Identifier: AGPL-3.0-only
"""Exercise actual schema and migration SQL with desktop SQLite (not an Android runtime test)."""
import pathlib
import re
import sqlite3

source = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/java/ch/kellerklar/local/CellarDb.java"
statements = re.findall(r'db.execSQL\("([^"]+)"\)', source.read_text())
creation = [x for x in statements if x.startswith("CREATE ")]
migration = [x for x in statements if x.startswith("ALTER TABLE")]
drops = [x for x in statements if x.startswith("DROP ")]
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
for version in (1,2,3,4,5,6):
    old=sqlite3.connect(":memory:")
    legacy_create=creation[0].replace(", wineSource TEXT NOT NULL DEFAULT ''","").replace(", drinkWindowEvidence TEXT NOT NULL DEFAULT ''","")
    for field in ("purchaseSource","removedReason","removedOn","removedNote"):
        legacy_create=legacy_create.replace(", "+field+" TEXT NOT NULL DEFAULT ''","")
    legacy_create=legacy_create.replace(", removedRating INTEGER","")
    if version<6:legacy_create=legacy_create.replace(", criticReviews TEXT NOT NULL DEFAULT '[]'","")
    if version<5:legacy_create=re.sub(r", cellar TEXT NOT NULL DEFAULT 'Mein Keller', cellarKey TEXT NOT NULL DEFAULT 'mein keller'","",legacy_create)
    if version<4:
        legacy_create=re.sub(r", (bottleMl|marketLowCents|marketValueCents) INTEGER|, (marketSource|marketAsOf) TEXT NOT NULL DEFAULT ''","",legacy_create)
    if version<3:
        legacy_create=re.sub(r", sharedSlot INTEGER NOT NULL DEFAULT 0 CHECK\(sharedSlot IN \(0,1\)\)","",legacy_create)
    if version==1:
        legacy_create=re.sub(r", (country|region|grapes|wineType) TEXT NOT NULL DEFAULT ''","",legacy_create)
    old.execute(legacy_create)
    if version<3:
        old.execute("CREATE UNIQUE INDEX unique_active_slot ON bottles(rackKey,slotKey) WHERE consumed=0 AND rackKey<>'' AND slotKey<>''")
    else:
        for statement in creation[1:]:
            if statement.startswith("CREATE TABLE"):continue
            old.execute(statement.replace("cellarKey,","").replace("cellarKey=NEW.cellarKey AND ","") if version<5 else statement)
    old.execute("INSERT INTO bottles(producer,name,rack,slot,rackKey,slotKey,notes,photo) VALUES('Domaine','Historic','A','01','a','01','note',?)",(b"photo",))
    if version>=2:old.execute("UPDATE bottles SET country='France',region='Burgund',grapes='Pinot Noir',wineType='Rotwein'")
    if version>=3:
        add(old,"B","Box",shared=1,vintage=2021);add(old,"B","Box",shared=1,vintage=2022)
    if version>=4:
        old.execute("UPDATE bottles SET bottleMl=750,marketLowCents=4200,marketValueCents=4500,marketSource='Example',marketAsOf='2026-12-22' WHERE name='Historic'")
    for statement in migration:
        field=statement.split(" ADD COLUMN ")[1].split()[0]
        if field in ("wineSource","purchaseSource","removedReason","removedOn","removedNote","removedRating","drinkWindowEvidence") or (version<6 and field=="criticReviews") or (version<5 and field in ("cellar","cellarKey")) or (version<4 and field in ("bottleMl","marketLowCents","marketValueCents","marketSource","marketAsOf")) or (version<3 and field=="sharedSlot") or (version==1 and field in ("country","region","grapes","wineType")):
            old.execute(statement)
    for statement in drops:old.execute(statement)
    for statement in creation[1:]:old.execute(statement)
    geo=("France","Burgund","Pinot Noir","Rotwein") if version>=2 else ("","","","")
    market=(750,4200,4500,"Example","2026-12-22") if version>=4 else (None,None,None,"","")
    assert old.execute("SELECT name,notes,photo,sharedSlot,country,region,grapes,wineType,bottleMl,marketLowCents,marketValueCents,marketSource,marketAsOf,cellar,cellarKey FROM bottles WHERE name='Historic'").fetchone()==("Historic","note",b"photo",0,*geo,*market,"Mein Keller","mein keller")
    assert old.execute("SELECT criticReviews FROM bottles WHERE name='Historic'").fetchone()==("[]",)
    assert old.execute("SELECT wineSource,drinkWindowEvidence FROM bottles WHERE name='Historic'").fetchone()==("","")
    if version>=3:assert old.execute("SELECT count(*) FROM bottles WHERE sharedSlot=1 AND rackKey='b'").fetchone()[0]==2
    rejected(lambda:add(old,"a","01",shared=1))
    old.execute("UPDATE bottles SET consumed=1")
    add(old,"a","01",shared=1);add(old,"A","01",shared=1)
print("SQLite: v1–v6 migration preserves market fields, photos, storage rules and sets default cellar.")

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


# Identical rack/slot names in distinct cellars do not conflict.
def add_cellar(conn,cellar,rack,slot,shared=0):
    return conn.execute("INSERT INTO bottles(producer,name,rack,slot,rackKey,slotKey,notes,cellar,cellarKey,sharedSlot) VALUES(?,?,?,?,?,?,?,?,?,?)",
      ("","Wine",rack,slot,rack.lower(),slot.lower(),"",cellar,cellar.strip().lower(),shared)).lastrowid
add_cellar(db,"Other cellar","A","1")
rejected(lambda:add_cellar(db,"other cellar","a","1"))
c=add_cellar(db,"Third cellar","B","Box",1)
add_cellar(db,"third cellar","b","box",1)
rejected(lambda:add_cellar(db,"THIRD CELLAR","B","Box",0))
rejected(lambda:db.execute("UPDATE bottles SET cellar='Mein Keller',cellarKey='mein keller',rack='A',slot='1',rackKey='a',slotKey='1' WHERE id=?",(c,)))
print("SQLite: cellar-scoped location uniqueness, shared compartment and moving conflicts passed.")

# Configured racks are unique per cellar; critic review data is independent of notes.
db.execute("INSERT INTO rack_layouts(cellar,rack,cellarKey,rackKey,rows,cols,prefix,coordinate) VALUES(?,?,?,?,?,?,?,?)",("Home","A","home","a",6,8,"A-",0))
db.execute("INSERT INTO rack_layouts(cellar,rack,cellarKey,rackKey,rows,cols,prefix,coordinate) VALUES(?,?,?,?,?,?,?,?)",("Other","A","other","a",6,8,"A-",0))
rejected(lambda:db.execute("INSERT INTO rack_layouts(cellar,rack,cellarKey,rackKey,rows,cols,prefix,coordinate) VALUES(?,?,?,?,?,?,?,?)",("HOME","a","home","a",6,8,"A-",0)))
db.execute("UPDATE bottles SET criticReviews=? WHERE id=?",('[{"critic":"Example"}]',c))
assert db.execute("SELECT notes,criticReviews FROM bottles WHERE id=?",(c,)).fetchone()==("",'[{"critic":"Example"}]')
print("SQLite: rack settings scoped by cellar, separate critic metadata passed.")

# Lettered wall preserves the numbering mode in the existing integer column.
db.execute("INSERT INTO rack_layouts(cellar,rack,cellarKey,rackKey,rows,cols,prefix,coordinate) VALUES(?,?,?,?,?,?,?,?)",("Home","Einzelflaschen","home","einzelflaschen",12,24,"",2))
assert db.execute("SELECT rows,cols,prefix,coordinate FROM rack_layouts WHERE rack='Einzelflaschen'").fetchone()==(12,24,"",2)
a=add_cellar(db,"Home","Einzelflaschen","A-24")
b=add_cellar(db,"Home","Einzelflaschen","B-01")
rejected(lambda:add_cellar(db,"home","einzelflaschen","b-01"))
db.execute("UPDATE bottles SET consumed=1 WHERE id=?",(a,))
add_cellar(db,"Home","Einzelflaschen","A-24")
print("SQLite: lettered wall settings, unique row/column positions and released slots passed.")

# Deleting a cellar affects its own bottles (including archived entries) and layouts only.
db.commit()
before_other=db.execute("SELECT count(*) FROM bottles WHERE cellarKey<>'home'").fetchone()[0]
before_home=db.execute("SELECT count(*) FROM bottles WHERE cellarKey='home'").fetchone()[0]
try:
    with db:
        removed=db.execute("DELETE FROM bottles WHERE cellarKey=?",("home",)).rowcount
        assert removed==before_home
        db.execute("DELETE FROM rack_layouts WHERE cellarKey=?",("home",))
        raise RuntimeError("simulate rollback")
except RuntimeError:
    pass
assert db.execute("SELECT count(*) FROM bottles WHERE cellarKey='home'").fetchone()[0]==before_home
assert db.execute("SELECT count(*) FROM rack_layouts WHERE cellarKey='home'").fetchone()[0]==2
with db:
    db.execute("DELETE FROM bottles WHERE cellarKey=?",("home",))
    db.execute("DELETE FROM rack_layouts WHERE cellarKey=?",("home",))
assert db.execute("SELECT count(*) FROM bottles WHERE cellarKey='home'").fetchone()[0]==0
assert db.execute("SELECT count(*) FROM bottles WHERE cellarKey<>'home'").fetchone()[0]==before_other
assert db.execute("SELECT count(*) FROM rack_layouts WHERE cellarKey='other'").fetchone()[0]==1
print("SQLite: cellar deletion is scoped; rollback preserves records and racks.")


# Location-only updates and multi-withdrawal leave historical metadata and photos intact.
u=add_cellar(db,"Privat","Kartons","Fach 1",1)
v=add_cellar(db,"Privat","Kartons","Fach 1",1)
w=add_cellar(db,"Privat","Kartons","Fach 1",1)
db.execute("UPDATE bottles SET name='Pinot',vintage=2021,notes='Tasting',photo=?,priceCents=3300 WHERE id=?", (b"image",u))
db.commit()
try:
    with db:
        for ident in (u,-1):
            if db.execute("UPDATE bottles SET consumed=1 WHERE id=? AND consumed=0",(ident,)).rowcount!=1:
                raise RuntimeError("stale selection")
except RuntimeError:
    pass
assert db.execute("SELECT consumed FROM bottles WHERE id=?",(u,)).fetchone()==(0,)
with db:
    for ident in (v,w):
        assert db.execute("UPDATE bottles SET consumed=1 WHERE id=? AND consumed=0",(ident,)).rowcount==1
assert db.execute("SELECT count(*) FROM bottles WHERE cellarKey='privat' AND consumed=0").fetchone()==(1,)
with db:
    assert db.execute("UPDATE bottles SET cellar=?,cellarKey=?,rack=?,rackKey=?,slot=?,slotKey=?,sharedSlot=? WHERE id=? AND consumed=0",
        ("Jahrgang","jahrgang","Regal","regal","A-01","a-01",0,u)).rowcount==1
assert db.execute("SELECT name,vintage,notes,photo,priceCents,cellarKey,slotKey FROM bottles WHERE id=?",(u,)).fetchone()==("Pinot",2021,"Tasting",b"image",3300,"jahrgang","a-01")
assert db.execute("SELECT count(*) FROM bottles WHERE cellarKey='privat' AND consumed=1").fetchone()==(2,)
print("SQLite: partial withdrawal, stale-selection rollback and location-only move preserve metadata and photo.")


# Move the entire active shared compartment across cellars in one location-only SQL update.
a=add_cellar(db,"Privat","Grossregal","Fach 3",1)
b=add_cellar(db,"Privat","Grossregal","Fach 3",1)
hist=add_cellar(db,"Privat","Grossregal","Fach 3",1)
neighbour=add_cellar(db,"Privat","Grossregal","Fach 4",1)
existing=add_cellar(db,"Verkostung","Grossregal","Fach 3",1)
blocked=add_cellar(db,"Verkostung","Grossregal","Einzelplatz",0)
db.execute("UPDATE bottles SET name='Merlot',vintage=2017,notes='Notiz',photo=?,priceCents=4200 WHERE id=?",(b"label",a))
db.execute("UPDATE bottles SET name='Riesling',vintage=2024,notes='Andere Notiz' WHERE id=?",(b,))
db.execute("UPDATE bottles SET consumed=1 WHERE id=?",(hist,))
db.commit()
# A conflicting single-place target must roll back every source bottle.
move="UPDATE bottles SET cellar=?,cellarKey=?,rack=?,rackKey=?,slot=?,slotKey=? WHERE consumed=0 AND sharedSlot=1 AND cellarKey=? AND rackKey=? AND slotKey=?"
try:
    with db:
        db.execute(move,("Verkostung","verkostung","Grossregal","grossregal","Einzelplatz","einzelplatz","privat","grossregal","fach 3"))
        assert False,"single-place target was accepted"
except sqlite3.IntegrityError:
    pass
assert db.execute("SELECT cellarKey FROM bottles WHERE id IN (?,?) ORDER BY id",(a,b)).fetchall()==[("privat",),("privat",)]
# The source and target are scoped to exact physical compartments; archive and neighbouring bottles do not move.
with db:
    assert db.execute(move,("Verkostung","verkostung","Grossregal","grossregal","Fach 3","fach 3","privat","grossregal","fach 3")).rowcount==2
assert db.execute("SELECT count(*) FROM bottles WHERE consumed=0 AND cellarKey='verkostung' AND rackKey='grossregal' AND slotKey='fach 3'").fetchone()[0]==3
assert db.execute("SELECT count(*) FROM bottles WHERE consumed=0 AND cellarKey='privat' AND rackKey='grossregal' AND slotKey='fach 3'").fetchone()[0]==0
assert db.execute("SELECT name,vintage,notes,photo,priceCents,cellarKey FROM bottles WHERE id=?",(a,)).fetchone()==("Merlot",2017,"Notiz",b"label",4200,"verkostung")
assert db.execute("SELECT name,vintage,notes,cellarKey FROM bottles WHERE id=?",(b,)).fetchone()==("Riesling",2024,"Andere Notiz","verkostung")
assert db.execute("SELECT cellarKey,slotKey,consumed FROM bottles WHERE id=?",(hist,)).fetchone()==("privat","fach 3",1)
assert db.execute("SELECT cellarKey,slotKey,consumed FROM bottles WHERE id=?",(neighbour,)).fetchone()==("privat","fach 4",0)
assert db.execute("SELECT cellarKey,slotKey FROM bottles WHERE id=?",(existing,)).fetchone()==("verkostung","fach 3")
print("SQLite: full compartment move/merge preserves IDs, labels, vintages and history; single-slot conflicts roll back.")


# Selected existing physical bottles can come from different cellars or no placement.
first=add_cellar(db,"Privat","","",0)
second=add_cellar(db,"Privat","Grossregal","Fach 4",1)
db.execute("UPDATE bottles SET name='Unsortiert',vintage=2020,photo=? WHERE id=?",(b"existing-label",first))
db.commit()
before=db.execute("SELECT count(*) FROM bottles").fetchone()[0]
selected_move="UPDATE bottles SET cellar=?,cellarKey=?,rack=?,rackKey=?,slot=?,slotKey=?,sharedSlot=? WHERE id=? AND consumed=0"
with db:
    for ident in (first,second):
        assert db.execute(selected_move,("Neuer Keller","neuer keller","Grossregal","grossregal","Fach 1","fach 1",1,ident)).rowcount==1
assert db.execute("SELECT count(*) FROM bottles").fetchone()[0]==before
assert db.execute("SELECT name,vintage,photo,cellarKey,sharedSlot FROM bottles WHERE id=?",(first,)).fetchone()==("Unsortiert",2020,b"existing-label","neuer keller",1)
assert db.execute("SELECT count(*) FROM bottles WHERE cellarKey='neuer keller' AND rackKey='grossregal' AND slotKey='fach 1' AND consumed=0").fetchone()[0]==2
# A single bottle can then move from the new shared compartment into an individual position.
with db:
    assert db.execute(selected_move,("Neuer Keller","neuer keller","Einzelregal","einzelregal","A01","a01",0,first)).rowcount==1
assert db.execute("SELECT slotKey,sharedSlot,photo FROM bottles WHERE id=?",(first,)).fetchone()==("a01",0,b"existing-label")
assert db.execute("SELECT slotKey,sharedSlot FROM bottles WHERE id=?",(second,)).fetchone()==("fach 1",1)
assert db.execute("SELECT count(*) FROM bottles").fetchone()[0]==before
print("SQLite: selected existing bottles can fill shared/single places without copying or losing records.")


# Upgrading 0.25 adds only the physical-view table; existing logical records stay untouched.
import json
v7=sqlite3.connect(":memory:")
for statement in creation:
    if "physical_rack_views" not in statement:v7.execute(statement)
first=add(v7,"Grossregal","Fach 2",shared=1,vintage=2021)
second=add(v7,"Grossregal","Fach 5",shared=1,vintage=2018)
v7.execute("UPDATE bottles SET cellar='Degustation',cellarKey='degustation',photo=? WHERE id=?",(b"label",first))
v7.execute("UPDATE bottles SET cellar='Jahrgangslager',cellarKey='jahrgangslager' WHERE id=?",(second,))
before=v7.execute("SELECT * FROM bottles ORDER BY id").fetchall()
v7.execute(next(x for x in creation if "physical_rack_views" in x))
links=json.dumps([{"cellar":"Degustation","rack":"Grossregal"},{"cellar":"Jahrgangslager","rack":"Grossregal"}])
v7.execute("INSERT INTO physical_rack_views VALUES(?,?,?,?,?,?,?)",("Grossregal","grossregal",2,3,0,1,links))
assert json.loads(v7.execute("SELECT links FROM physical_rack_views").fetchone()[0])[1]["cellar"]=="Jahrgangslager"
assert v7.execute("SELECT * FROM bottles ORDER BY id").fetchall()==before
v7.execute("DELETE FROM physical_rack_views WHERE nameKey='grossregal'")
assert v7.execute("SELECT * FROM bottles ORDER BY id").fetchall()==before
print("SQLite: v7→v8 physical rack configuration is independent and leaves both cellars intact.")

# v8 to v9: optional metadata is additive. The exact existing bottles and photos are unchanged.
v8=sqlite3.connect(":memory:")
original_create=creation[0].replace(", drinkWindowEvidence TEXT NOT NULL DEFAULT ''","")
for field in ("purchaseSource","removedReason","removedOn","removedNote"):
    original_create=original_create.replace(", "+field+" TEXT NOT NULL DEFAULT ''","")
original_create=original_create.replace(", removedRating INTEGER","")
v8.execute(original_create)
for statement in creation[1:]:v8.execute(statement)
origin=add(v8,"Einzelregal","A01",vintage=2021,name="Historic")
v8.execute("UPDATE bottles SET photo=?,notes='Notiz' WHERE id=?",(b"label",origin))
before=v8.execute("SELECT * FROM bottles").fetchone()
for statement in migration:
    if statement.split(" ADD COLUMN ")[1].split()[0] in ("purchaseSource","removedReason","removedOn","removedNote","removedRating"):
        v8.execute(statement)
after=v8.execute("SELECT * FROM bottles").fetchone()
assert after[:len(before)]==before and after[len(before):]==("","","","",None)
v8.execute("UPDATE bottles SET consumed=1, removedReason='Getrunken', removedOn='2026-12-28', removedRating=4, purchaseSource='Händler' WHERE id=?",(origin,))
assert v8.execute("SELECT photo,notes,removedRating,purchaseSource FROM bottles WHERE id=?",(origin,)).fetchone()==(b"label","Notiz",4,"Händler")
occupied=add(v8,"Einzelregal","A01");v8.commit()
try:
    with v8:
        v8.execute("UPDATE bottles SET consumed=0,removedReason='',removedOn='',removedNote='',removedRating=NULL WHERE id=? AND consumed=1",(origin,))
    raise AssertionError("Restore to occupied position accepted")
except sqlite3.IntegrityError: pass
assert v8.execute("SELECT consumed,removedRating FROM bottles WHERE id=?",(origin,)).fetchone()==(1,4)
v8.execute("DELETE FROM bottles WHERE id=?",(occupied,))
v8.execute("UPDATE bottles SET consumed=0,removedReason='',removedOn='',removedNote='',removedRating=NULL WHERE id=?",(origin,))
assert v8.execute("SELECT photo,notes,purchaseSource,removedRating FROM bottles WHERE id=?",(origin,)).fetchone()==(b"label","Notiz","Händler",None)
# Equivalent conditional photo update prevents overwrite of an existing label.
missing=add(v8,"Einzelregal","A02",vintage=2021,name="Historic")
assert v8.execute("UPDATE bottles SET photo=? WHERE id=? AND consumed=0 AND (photo IS NULL OR length(photo)=0)",(b"label",missing)).rowcount==1
assert v8.execute("UPDATE bottles SET photo=? WHERE id=? AND consumed=0 AND (photo IS NULL OR length(photo)=0)",(b"other",missing)).rowcount==0
assert v8.execute("SELECT photo FROM bottles WHERE id=?",(missing,)).fetchone()==(b"label",)
print("SQLite: v8→v9 migration preserves data, withdrawal metadata and photo-copy guards verified.")


# v9 → v10: geometry is strictly additive, legacy dimensions and actual bottle addresses survive.
v9=sqlite3.connect(":memory:")
for statement in creation:
    statement=statement.replace(", drinkWindowEvidence TEXT NOT NULL DEFAULT ''","")
    if "CREATE TABLE IF NOT EXISTS rack_layouts" in statement:
        statement=statement.replace(", geometry TEXT NOT NULL DEFAULT ''","")
    v9.execute(statement)
v9.execute("INSERT INTO rack_layouts VALUES(?,?,?,?,?,?,?,?)",("Home","Wall","home","wall",12,24,"",2))
old_wine=add(v9,"Wall","A01",vintage=2023)
v9.execute("UPDATE bottles SET cellar='Home',cellarKey='home',photo=? WHERE id=?",(b"label",old_wine))
before_rack=v9.execute("SELECT * FROM rack_layouts").fetchone()
before_bottles=v9.execute("SELECT * FROM bottles").fetchall()
v9.execute(next(x for x in migration if "ALTER TABLE rack_layouts ADD COLUMN geometry" in x))
assert v9.execute("SELECT * FROM rack_layouts").fetchone()==before_rack+("",)
assert v9.execute("SELECT * FROM bottles").fetchall()==before_bottles
v9.execute("UPDATE rack_layouts SET rows=17,cols=28,geometry=? WHERE cellarKey='home' AND rackKey='wall'",("0\t0\tA-01",))
assert v9.execute("SELECT * FROM bottles").fetchall()==before_bottles
assert v9.execute("SELECT geometry FROM rack_layouts").fetchone()[0]=="0\t0\tA-01"
print("SQLite: v9→v10 geometry-only migration and layout writes preserve all bottle records and label photos.")

# Confirmed correction changes one column only, rejects stale selection,
# and rolls back the entire group if one record has changed.
db_type=sqlite3.connect(":memory:")
for statement in creation:db_type.execute(statement)
a=add(db_type,"Test","A01",name="Synthetic wine")
b=add(db_type,"Test","A02",name="Synthetic wine")
db_type.execute("UPDATE bottles SET wineType=?,photo=?,notes=? WHERE id IN (?,?)",("Rotwei",b"label-image","Keep me",a,b))
db_type.commit()
before=db_type.execute("SELECT * FROM bottles ORDER BY id").fetchall()
try:
    with db_type:
        assert db_type.execute("UPDATE bottles SET wineType=? WHERE id=? AND consumed=0 AND wineType=?",("Rotwein",a,"Rotwei")).rowcount==1
        if db_type.execute("UPDATE bottles SET wineType=? WHERE id=? AND consumed=0 AND wineType=?",("Rotwein",b,"Stale")).rowcount!=1:
            raise ValueError("stale")
except ValueError:pass
assert db_type.execute("SELECT * FROM bottles ORDER BY id").fetchall()==before
with db_type:
    for ident in (a,b):
        assert db_type.execute("UPDATE bottles SET wineType=? WHERE id=? AND consumed=0 AND wineType=?",("Rotwein",ident,"Rotwei")).rowcount==1
after=db_type.execute("SELECT * FROM bottles ORDER BY id").fetchall()
colnames=[x[1] for x in db_type.execute("PRAGMA table_info(bottles)")]
wine_type_col=colnames.index("wineType")
for orig,new in zip(before,after):
    assert new[wine_type_col]=="Rotwein"
    assert all(orig[i]==new[i] for i in range(len(orig)) if i!=wine_type_col)
print("SQLite: confirmed wine type correction changes only wineType; stale update rolls back all rows.")


# v10 -> v11: new provenance column only, no other records or rack geometry changed.
v10=sqlite3.connect(":memory:")
for statement in creation:
    v10.execute(statement.replace(", drinkWindowEvidence TEXT NOT NULL DEFAULT ''",""))
first=add(v10,"Wall","A01",name="Synthetic private wine",vintage=2018)
second=add(v10,"Wall","A02",name="Synthetic private wine",vintage=2018)
v10.execute("UPDATE bottles SET photo=?, notes='Preserve', drinkFrom=2025, drinkUntil=2040, peakFrom=2029, peakUntil=2034 WHERE id=?",(b"old label",first))
v10.execute("UPDATE bottles SET photo=?, notes='Preserve',priceCents=1000 WHERE id=?",(b"another label",second))
v10.execute("INSERT INTO rack_layouts VALUES(?,?,?,?,?,?,?,?,?)",("Home","Wall","home","wall",12,24,"",2,""))
before=v10.execute("SELECT * FROM bottles ORDER BY id").fetchall()
rack_before=v10.execute("SELECT * FROM rack_layouts").fetchall()
v10.execute(next(x for x in migration if "ADD COLUMN drinkWindowEvidence" in x))
assert v10.execute("SELECT * FROM bottles ORDER BY id").fetchall()==[r+("",) for r in before]
assert v10.execute("SELECT * FROM rack_layouts").fetchall()==rack_before
for ident in (first,second):
    v10.execute("UPDATE bottles SET drinkFrom=?,drinkUntil=?,drinkWindowEvidence=? WHERE id=? AND consumed=0 AND drinkFrom IS NULL AND drinkUntil IS NULL",
                (2027,2035,"Schätzung (begründet): Test https://example.test",ident))
assert v10.execute("SELECT drinkFrom,drinkUntil,peakFrom,peakUntil,drinkWindowEvidence,photo FROM bottles WHERE id=?",(first,)).fetchone()==(2025,2040,2029,2034,"",b"old label")
assert v10.execute("SELECT drinkFrom,drinkUntil,drinkWindowEvidence,priceCents,photo FROM bottles WHERE id=?",(second,)).fetchone()==(2027,2035,"Schätzung (begründet): Test https://example.test",1000,b"another label")
assert v10.execute("SELECT * FROM rack_layouts").fetchall()==rack_before
print("SQLite: v10→v11 adds provenance, preserves inventory, manual drinking windows, notes, photos and geometry.")
