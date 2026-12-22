"""Exercise the exact admission statement against SQLite with concurrent writes."""
import concurrent.futures, pathlib, re, sqlite3, tempfile, uuid
here=pathlib.Path(__file__).parent
schema=(here/"schema.sql").read_text()
query=re.search(r'"(INSERT INTO usage\(id,day,customer\) SELECT .*? RETURNING id)"',(here/"worker.mjs").read_text()).group(1)
with tempfile.TemporaryDirectory() as tmp:
    db=pathlib.Path(tmp)/"test.db"
    with sqlite3.connect(db) as c:
        c.executescript(schema)
        c.executemany("INSERT INTO customers(id) VALUES(?)",[(f"u{i}",) for i in range(8)])
    def reserve(user):
        with sqlite3.connect(db,timeout=20) as c:
            d="2026-12-22"
            return c.execute(query,(str(uuid.uuid4()),d,user,user,d,d,user)).fetchone() is not None
    with concurrent.futures.ThreadPoolExecutor(max_workers=12) as pool:
        assert sum(pool.map(reserve,["u0"]*20))==10
        assert sum(pool.map(reserve,[f"u{i%7+1}" for i in range(100)]))==40
    with sqlite3.connect(db) as c:
        assert c.execute("SELECT count(*) FROM usage").fetchone()[0]==50
        c.execute("DELETE FROM usage")
        c.execute("UPDATE settings SET paused=1")
    assert not reserve("u1")
    with sqlite3.connect(db) as c:
        c.execute("UPDATE settings SET paused=0")
        c.execute("UPDATE customers SET disabled=1 WHERE id='u1'")
    assert not reserve("u1")
    assert reserve("u2")
print("Concurrent global quota, per-user quota, pause and disabled account checks passed")
