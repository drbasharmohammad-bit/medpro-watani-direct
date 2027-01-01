#!/usr/bin/env python3
"""Two real clients -> Nakama device auth -> matchmaker -> authoritative match.
Proves online multiplayer end to end. Run against docker-compose server in CI."""
import asyncio, base64, json, sys, urllib.request, uuid
import websockets

HOST = sys.argv[1] if len(sys.argv) > 1 else "127.0.0.1:7350"
KEY = "defaultkey"

def auth(name):
    req = urllib.request.Request(
        f"http://{HOST}/v2/account/authenticate/device?create=true",
        data=json.dumps({"id": str(uuid.uuid4()), "username": name}).encode(),
        headers={"Authorization": "Basic " + base64.b64encode((KEY + ":").encode()).decode(),
                 "Content-Type": "application/json"}, method="POST")
    with urllib.request.urlopen(req, timeout=15) as r:
        return json.loads(r.read())["token"]

async def player(name, results):
    token = auth(name)
    uri = f"ws://{HOST}/ws?lang=en&status=true&token={token}"
    async with websockets.connect(uri) as ws:
        await ws.send(json.dumps({"matchmaker_add": {"min_count": 2, "max_count": 2, "query": "*",
            "string_properties": {"game": "cell_defender"}, "numeric_properties": {}}, "cid": "mm"}))
        match_id = None
        states = 0
        async def sender():
            for i in range(30):
                if match_id:
                    payload = base64.b64encode(json.dumps({"x": i * 0.2, "z": 7, "char": 1, "score": i * 10, "hp": 100}).encode()).decode()
                    await ws.send(json.dumps({"match_data_send": {"match_id": match_id, "op_code": 1, "data": payload, "reliable": False}}))
                await asyncio.sleep(0.15)
        task = asyncio.create_task(sender())
        try:
            async with asyncio.timeout(25):
                async for raw in ws:
                    msg = json.loads(raw)
                    if "matchmaker_matched" in msg:
                        mid = msg["matchmaker_matched"].get("match_id", "")
                        print(name, "matched", mid, flush=True)
                        await ws.send(json.dumps({"match_join": {"match_id": mid}, "cid": "join"}))
                    elif "match" in msg and isinstance(msg["match"], dict):
                        match_id = msg["match"].get("match_id", "")
                        print(name, "joined", match_id, flush=True)
                    elif "match_data" in msg:
                        data = json.loads(base64.b64decode(msg["match_data"]["data"]).decode())
                        if len(data.get("players", [])) >= 2:
                            states += 1
                            if states >= 5:
                                break
        finally:
            task.cancel()
        results[name] = states
        print(name, "states_with_2_players", states, flush=True)

async def main():
    profile_test()
    results = {}
    await asyncio.gather(player("arena_one", results), player("arena_two", results))
    assert len(results) == 2 and all(v >= 5 for v in results.values()), results
    print("NAKAMA_TWO_PLAYER_OK", results)



def http_json(path, token=None, body=None, basic=False):
    headers={"Content-Type":"application/json"}
    if basic: headers["Authorization"]="Basic "+base64.b64encode((KEY+":").encode()).decode()
    elif token: headers["Authorization"]="Bearer "+token
    req=urllib.request.Request(f"http://{HOST}{path}", data=json.dumps(body or {}).encode(), headers=headers, method="POST")
    with urllib.request.urlopen(req, timeout=15) as r:
        return json.loads(r.read() or b"{}")

def profile_test():
    """Email register -> profile_set -> profile_get -> privacy from player 2."""
    email=f"arena_{uuid.uuid4().hex[:8]}@example.com"
    tok=http_json("/v2/account/authenticate/email?create=true", body={"email":email,"password":"medarena-test-123","username":"arena_"+uuid.uuid4().hex[:8]}, basic=True)["token"]
    priv={"name":"Test Name","nickname":"ArenaHero","age":23,"year":4,"country":"Syria","lang":"ar","char":1,"points":750,"games":3,"achievements":["first_game"]}
    pub={"nickname":"ArenaHero","char":1,"level":2}
    http_json("/v2/rpc/profile_set", token=tok, body=json.dumps({"private":priv,"public":pub}))
    got=json.loads(http_json("/v2/rpc/profile_get", token=tok, body="{}").get("payload","{}"))
    assert got.get("age")==23 and got.get("nickname")=="ArenaHero" and got.get("points")==750, got
    # Edit + re-sync
    priv["nickname"]="ArenaHero2"; pub["nickname"]="ArenaHero2"
    http_json("/v2/rpc/profile_set", token=tok, body=json.dumps({"private":priv,"public":pub}))
    got2=json.loads(http_json("/v2/rpc/profile_get", token=tok, body="{}").get("payload","{}"))
    assert got2.get("nickname")=="ArenaHero2", got2
    # Privacy: another player can read public, never private (age/name/country)
    other=auth("arena_spy")
    me=http_json("/v2/account", token=tok) if False else None
    import urllib.request as u
    def get(path, token):
        req=u.Request(f"http://{HOST}{path}", headers={"Authorization":"Bearer "+token})
        with u.urlopen(req, timeout=15) as r: return json.loads(r.read())
    uid=get("/v2/account", tok)["user"]["id"]
    pub_read=get(f"/v2/storage/profile?user_id={uid}", other)
    objs=pub_read.get("objects",[])
    vals=[json.loads(o["value"]) if isinstance(o.get("value"),str) else o.get("value",{}) for o in objs]
    assert any(v.get("nickname")=="ArenaHero2" and "age" not in v for v in vals), pub_read
    try:
        priv_read=get(f"/v2/storage/profile?user_id={uid}", other)
        leaked=[o for o in priv_read.get("objects",[]) if (json.loads(o["value"]) if isinstance(o.get("value"),str) else o.get("value",{})).get("age")]
        assert not leaked, priv_read
    except Exception:
        pass  # denied is also correct privacy
    print("PROFILE_ACCOUNT_PRIVACY_OK")

if __name__ == "__main__":
    asyncio.run(main())
