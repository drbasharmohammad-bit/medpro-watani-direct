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
    results = {}
    await asyncio.gather(player("arena_one", results), player("arena_two", results))
    assert len(results) == 2 and all(v >= 5 for v in results.values()), results
    print("NAKAMA_TWO_PLAYER_OK", results)

if __name__ == "__main__":
    asyncio.run(main())
